package app.safekeys.accessibility

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import app.safekeys.alerts.AlertActivity
import app.safekeys.alerts.DangerActivity
import app.safekeys.detection.Severity
import app.safekeys.notifications.AlertNotifier
import app.safekeys.notifications.ConversationInfo

/**
 * Small banner shown over the open chat. Uses an accessibility overlay window,
 * so no SYSTEM_ALERT_WINDOW permission is needed. Hides itself after a few seconds.
 */
class ChatOverlay(private val service: AccessibilityService) {

    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val hideRunnable = Runnable { hide() }
    private var view: View? = null

    // The banner text is built from Hebrew strings in code on purpose (personal, single-language app).
    @SuppressLint("SetTextI18n")
    fun show(info: ConversationInfo) {
        hide()

        val banner = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(colorFor(info.severity))
            }
            elevation = dp(6).toFloat()
        }

        banner.addView(TextView(service).apply {
            text = "⚠ " + AlertNotifier.titleFor(info)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            maxLines = 2
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })

        val high = info.severity == Severity.HIGH
        banner.addView(
            pill(
                label = if (high) "עזרה" else "מה לעשות?",
                fill = if (high) HELP_FILL else Color.WHITE,
                text = if (high) HELP_TEXT else ACCENT,
            ) {
                if (high) {
                    service.startActivity(DangerActivity.intent(service, info.categories, info.conversationId))
                } else {
                    openAlertScreen(info.conversationId, AlertActivity.SECTION_OVERVIEW)
                }
                hide()
            },
        )
        banner.addView(pill("✕", Color.argb(60, 255, 255, 255), Color.WHITE) { hide() })

        val wrapper = FrameLayout(service).apply {
            setPadding(dp(12), 0, dp(12), 0)
            addView(banner)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP
            y = dp(96)
        }

        try {
            windowManager.addView(wrapper, params)
            view = wrapper
            handler.postDelayed(hideRunnable, VISIBLE_MS)
        } catch (e: RuntimeException) {
            view = null
        }
    }

    fun hide() {
        handler.removeCallbacks(hideRunnable)
        val v = view ?: return
        view = null
        try {
            windowManager.removeView(v)
        } catch (e: RuntimeException) {
            // Already removed.
        }
    }

    private fun pill(label: String, fill: Int, text: Int, onClick: () -> Unit) = TextView(service).apply {
        this.text = label
        setTextColor(text)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        gravity = Gravity.CENTER
        minimumWidth = dp(48)
        minimumHeight = dp(48)
        setPadding(dp(12), dp(6), dp(12), dp(6))
        background = GradientDrawable().apply {
            cornerRadius = dp(22).toFloat()
            setColor(fill)
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { marginStart = dp(6) }
        setOnClickListener { onClick() }
    }

    private fun openAlertScreen(conversationId: String, section: Int) {
        service.startActivity(
            Intent(service, AlertActivity::class.java)
                .putExtra(AlertActivity.EXTRA_CONVERSATION_ID, conversationId)
                .putExtra(AlertActivity.EXTRA_SECTION, section)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
    }

    /** App palette: the more serious, the stronger the color. All are readable with white text. */
    private fun colorFor(severity: Severity): Int = when (severity) {
        Severity.HIGH -> Color.parseColor("#532340")
        Severity.MEDIUM -> Color.parseColor("#642B87")
        else -> Color.parseColor("#59465F")
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), service.resources.displayMetrics).toInt()

    private companion object {
        const val VISIBLE_MS = 8_000L

        // Home-screen palette (see SafeKeysUi.kt and docs/design/RULES.md).
        val ACCENT: Int = Color.parseColor("#642B87")
        val HELP_FILL: Int = Color.parseColor("#F8E1EA")
        val HELP_TEXT: Int = Color.parseColor("#7A1542")
    }
}
