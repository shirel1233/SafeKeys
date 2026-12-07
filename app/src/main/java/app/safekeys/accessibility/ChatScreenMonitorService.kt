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
import app.safekeys.detection.Severity
import app.safekeys.notifications.AlertNotifier
import app.safekeys.notifications.Alerts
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
        val fresh = tracker.process(conversationId, chat.messages, snapshot.height, now)

        for (message in fresh) {
            val detection = ClassifierProvider.get(this).classify(message.text)
            val decision = Alerts.policy(this).evaluate(conversationId, detection, now)
            if (!decision.show) continue

            val previous = ConversationRegistry.get(conversationId)
            val info = ConversationInfo(
                conversationId = conversationId,
                packageName = pkg,
                appLabel = appLabel,
                sender = chat.title,
                severity = decision.severity,
                categories = detection.categories + (previous?.categories ?: emptySet()),
                count = decision.count,
                lastFlaggedAt = now,
                openConversation = previous?.openConversation,
            )
            ConversationRegistry.put(info)
            AppState.recordAlert(StatSource.SCREEN, detection.severity)

            if (decision.loud && Escalation.isUrgent(detection)) {
                // Danger: open the full-screen help right away (accessibility services may
                // start activities). The notification stays as a quiet record with actions.
                overlay.hide()
                AlertNotifier.show(this, info, loud = false)
                startActivity(DangerActivity.intent(this, info.categories, conversationId))
                continue
            }

            if (!settings.overlayEnabled) {
                // No banner: the notification is the alert.
                AlertNotifier.show(this, info, loud = decision.loud)
                continue
            }

            // The chat is open, so the overlay is the main alert. The notification is updated
            // quietly to keep the action buttons, and only HIGH also makes sound.
            AlertNotifier.show(this, info, loud = decision.loud && decision.severity == Severity.HIGH)
            if (decision.loud) overlay.show(info)
        }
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
