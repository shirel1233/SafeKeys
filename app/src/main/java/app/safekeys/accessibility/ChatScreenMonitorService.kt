package app.safekeys.accessibility

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.view.View
import android.view.accessibility.AccessibilityEvent
import app.safekeys.alerts.DangerActivity
import app.safekeys.data.AppSettings
import app.safekeys.data.AppState
import app.safekeys.data.Layer
import app.safekeys.data.MonitoringRules
import app.safekeys.data.StatSource
import app.safekeys.detection.ClassifierProvider
import app.safekeys.detection.Escalation
import app.safekeys.detection.HybridClassifier
import app.safekeys.detection.Severity
import app.safekeys.notifications.AlertNotifier
import app.safekeys.notifications.Alerts
import app.safekeys.notifications.ActiveConversationLookup
import app.safekeys.notifications.ConversationIds
import app.safekeys.notifications.ConversationInfo
import app.safekeys.notifications.ConversationRegistry
import app.safekeys.notifications.MonitoredApps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

/**
 * Main layer for incoming messages: reads the OPEN chat in monitored apps only,
 * finds new incoming messages, analyses them on the device and shows an overlay.
 *
 * Privacy:
 *  - receives events only from the monitored chat apps (package filter in the config,
 *    checked again here); banking, payment and all other apps are never read
 *  - password fields and the message input field are never read
 *  - screen text is analysed in memory and dropped; only hashes are remembered
 */
class ChatScreenMonitorService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val tracker = NewMessageTracker()
    private lateinit var overlay: ChatOverlay
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var settingsJob: Job? = null

    private var pendingPackage: String? = null
    private val processRunnable = Runnable { processScreen() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay = ChatOverlay(this)
        AlertNotifier.ensureChannels(this)

        // Receive events only from the apps the user selected (plus the default SMS app,
        // which can't be listed statically). Updated whenever the selection changes.
        settingsJob = scope.launch {
            AppState.settings
                .distinctUntilChangedBy { it.monitoredApps to it.screenLayerEnabled }
                .collect { applyPackageFilter(it) }
        }
    }

    private fun applyPackageFilter(s: AppSettings) {
        val sms = Telephony.Sms.getDefaultSmsPackage(this)
        val packages = if (s.screenLayerEnabled) MonitoredApps.packagesFor(s.monitoredAppSet, sms) else emptySet()
        serviceInfo = serviceInfo.apply {
            // An empty array would mean "all apps", so use a name that matches nothing.
            packageNames = packages.ifEmpty { setOf(NO_PACKAGE) }.toTypedArray()
        }
        if (packages.isEmpty()) overlay.hide()
    }

    private fun isActiveFor(pkg: String): Boolean {
        val key = MonitoredApps.appKey(this, pkg) ?: return false
        return MonitoringRules.isActive(AppState.settings.value, Layer.SCREEN, key, System.currentTimeMillis())
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (!isActiveFor(pkg)) {
            // Paused (Incognito / switched off): forget what was on screen, so messages
            // that arrived during the pause are absorbed silently when monitoring resumes.
            overlay.hide()
            tracker.clear()
            return
        }

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            tracker.onWindowChanged(System.currentTimeMillis())
            overlay.hide()
        }

        // Content changes come in bursts; analyse once things settle.
        pendingPackage = pkg
        handler.removeCallbacks(processRunnable)
        handler.postDelayed(processRunnable, DEBOUNCE_MS)
    }

    private fun processScreen() {
        val pkg = pendingPackage ?: return
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return
        val appLabel = MonitoredApps.labelFor(this, pkg) ?: return
        if (!isActiveFor(pkg)) return
        val settings = AppState.settings.value

        val deviceRtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val rtl = deviceRtl != settings.flipChatSides
        val snapshot = NodeReader.read(root, pkg, rtl) ?: return
        val chat = ChatScreenParser.parse(snapshot) ?: return

        val conversationId = ConversationIds.of(ConversationIds.key(pkg, chat.title))
        val now = System.currentTimeMillis()
        ActiveConversationLookup.remember(pkg, conversationId, now)
        val fresh = tracker.process(conversationId, chat.messages, snapshot.height, now)

        val appKey = MonitoredApps.appKey(this, pkg) ?: return
        for (message in fresh) {
            // Each message is decided on its own; a slow server answer does not hold up the others.
            scope.launch {
                handleIncoming(
                    IncomingScreenMessage(
                        text = message.text,
                        conversationId = conversationId,
                        packageName = pkg,
                        appKey = appKey,
                        appLabel = appLabel,
                        sender = chat.title,
                        overlayEnabled = settings.overlayEnabled,
                    ),
                )
            }
        }
    }

    private class IncomingScreenMessage(
        val text: String,
        val conversationId: String,
        val packageName: String,
        val appKey: String,
        val appLabel: String,
        val sender: String,
        val overlayEnabled: Boolean,
    )

    private suspend fun handleIncoming(message: IncomingScreenMessage) {
        val outcome = ClassifierProvider.hybrid(this).analyzeIncoming(
            HybridClassifier.Incoming(message.text, message.conversationId, Layer.SCREEN, message.appKey),
        )
        if (outcome.skipped) return
        if (!isActiveFor(message.packageName)) return

        val detection = outcome.detection
        val now = System.currentTimeMillis()
        val decision = Alerts.policy(this).evaluate(message.conversationId, detection, now)
        if (!decision.show) return

        val previous = ConversationRegistry.get(message.conversationId)
        val info = ConversationInfo(
            conversationId = message.conversationId,
            packageName = message.packageName,
            appLabel = message.appLabel,
            sender = message.sender,
            severity = decision.severity,
            categories = detection.categories + (previous?.categories ?: emptySet()),
            count = decision.count,
            lastFlaggedAt = now,
            openConversation = previous?.openConversation,
            suggestions = detection.suggestions,
            escalated = detection.escalation,
        )
        ConversationRegistry.put(info)
        AppState.recordAlert(StatSource.SCREEN, detection.severity)
        // An escalated MEDIUM is louder, but it is not an emergency.
        val loud = decision.loud || detection.escalation

        if (loud && Escalation.isUrgent(detection)) {
            // Danger: open the full-screen help right away (accessibility services may
            // start activities). The notification stays as a quiet record with actions.
            overlay.hide()
            AlertNotifier.show(this, info, loud = false)
            startActivity(DangerActivity.intent(this, info.categories, message.conversationId))
            return
        }

        if (!message.overlayEnabled) {
            // No banner: the notification is the alert.
            AlertNotifier.show(this, info, loud = loud)
            return
        }

        // The chat is open, so the overlay is the main alert. The notification is updated
        // quietly to keep the action buttons, and only HIGH also makes sound.
        AlertNotifier.show(this, info, loud = loud && decision.severity == Severity.HIGH)
        // A late answer may arrive after the user left the chat: then only the notification is kept.
        if (loud && rootInActiveWindow?.packageName?.toString() == message.packageName) overlay.show(info)
    }

    override fun onInterrupt() {
        overlay.hide()
    }

    override fun onDestroy() {
        handler.removeCallbacks(processRunnable)
        if (::overlay.isInitialized) overlay.hide()
        tracker.clear()
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val DEBOUNCE_MS = 400L
        const val NO_PACKAGE = "app.safekeys.none"
    }
}
