package app.safekeys.notifications

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.safekeys.data.AppState
import app.safekeys.data.Layer
import app.safekeys.data.MonitoringRules
import app.safekeys.data.StatSource
import app.safekeys.detection.ClassifierProvider
import app.safekeys.detection.Escalation

/**
 * Backup layer for incoming messages: reads chat notifications of monitored apps only,
 * analyses the newest message on the device, and shows a SafeKeys alert when needed.
 * The message text is never stored.
 */
class NotificationMonitorService : NotificationListenerService() {

    /** Recent fingerprints (hashes) to skip re-posted notifications. */
    private val seen = LinkedHashSet<Int>()

    override fun onCreate() {
        super.onCreate()
        AlertNotifier.ensureChannels(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val appLabel = MonitoredApps.labelFor(this, sbn.packageName) ?: return
        val appKey = MonitoredApps.appKey(this, sbn.packageName) ?: return
        // Consent, Incognito, layer switch and the user's app selection.
        if (!MonitoringRules.isActive(AppState.settings.value, Layer.NOTIFICATIONS, appKey, System.currentTimeMillis())) return
        val message = IncomingMessageExtractor.extract(sbn) ?: return

        if (!rememberFingerprint(message.fingerprint)) return

        val detection = ClassifierProvider.get(this).classify(message.text)
        val conversationId = ConversationIds.of(message.conversationKey)
        val now = System.currentTimeMillis()
        val decision = Alerts.policy(this).evaluate(conversationId, detection, now)
        if (!decision.show) return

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
            openConversation = sbn.notification.contentIntent,
        )
        ConversationRegistry.put(info)
        AppState.recordAlert(StatSource.NOTIFICATIONS, detection.severity)
        // A notification listener may not open screens from the background, so urgent
        // situations use a full-screen intent instead.
        AlertNotifier.show(this, info, loud = decision.loud, fullScreen = Escalation.isUrgent(detection))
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
