package app.safekeys.notifications

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.safekeys.data.AppState
import app.safekeys.data.Layer
import app.safekeys.data.MonitoringRules
import app.safekeys.data.StatSource
import app.safekeys.detection.ClassifierProvider
import app.safekeys.detection.Escalation
import app.safekeys.detection.HybridClassifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Checks the newest message in notifications from monitored apps.
 * The message text is never stored.
 */
class NotificationMonitorService : NotificationListenerService() {

    private val seen = LinkedHashSet<Int>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        AlertNotifier.ensureChannels(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val appLabel = MonitoredApps.labelFor(this, sbn.packageName) ?: return
        val appKey = MonitoredApps.appKey(this, sbn.packageName) ?: return
        if (!MonitoringRules.isActive(AppState.settings.value, Layer.NOTIFICATIONS, appKey, System.currentTimeMillis())) return
        val message = IncomingMessageExtractor.extract(sbn) ?: return
        if (!rememberFingerprint(message.fingerprint)) return

        val conversationId = ConversationIds.of(message.conversationKey)
        ActiveConversationLookup.remember(sbn.packageName, conversationId)
        val openIntent = sbn.notification.contentIntent
        scope.launch {
            // Local result at once for HIGH; otherwise the server answer (or the local one after a short wait).
            val outcome = ClassifierProvider.hybrid(this@NotificationMonitorService).analyzeIncoming(
                HybridClassifier.Incoming(message.text, conversationId, Layer.NOTIFICATIONS, appKey),
            )
            if (outcome.skipped) return@launch

            val detection = outcome.detection
            val now = System.currentTimeMillis()
            val decision = Alerts.policy(this@NotificationMonitorService).evaluate(conversationId, detection, now)
            if (!decision.show) return@launch

            val info = ConversationInfo(
                conversationId = conversationId,
                packageName = message.packageName,
                appLabel = appLabel,
                sender = message.sender,
                severity = decision.severity,
                categories = detection.categories +
                        (ConversationRegistry.get(conversationId)?.categories ?: emptySet()),
                count = decision.count,
                lastFlaggedAt = now,
                openConversation = openIntent,
                suggestions = detection.suggestions,
                escalated = detection.escalation,
            )
            ConversationRegistry.put(info)
            AppState.recordAlert(StatSource.NOTIFICATIONS, detection.severity)
            AlertNotifier.show(
                this@NotificationMonitorService,
                info,
                // An escalated MEDIUM is louder, but it is not an emergency.
                loud = decision.loud || detection.escalation,
                fullScreen = Escalation.isUrgent(detection),
                latestCategories = detection.categories,
            )
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun rememberFingerprint(fp: Int): Boolean {
        if (!seen.add(fp)) return false
        while (seen.size > MAX_SEEN) seen.remove(seen.first())
        return true
    }

    private companion object {
        const val MAX_SEEN = 300
    }
}
