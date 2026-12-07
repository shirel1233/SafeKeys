package app.safekeys.keyboard

import android.graphics.Color
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.inputmethodservice.InputMethodService
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import app.safekeys.alerts.DangerActivity
import app.safekeys.alerts.HelpActions
import app.safekeys.data.AppState
import app.safekeys.data.Layer
import app.safekeys.data.MonitoringRules
import app.safekeys.data.StatSource
import app.safekeys.detection.Escalation
import app.safekeys.detection.Helpline
import app.safekeys.detection.Category
import app.safekeys.detection.ClassifierProvider
import app.safekeys.detection.Detection
import app.safekeys.detection.SoftenSuggestions

/**
 * Hebrew / English keyboard with an outgoing-text warning strip.
 *
 * Privacy:
 *  - The text is read only to analyse the current sentence, in memory, and is never stored or sent.
 *  - Password, number, phone, email and URI fields are never analysed.
 *  - Nothing is blocked: the strip only suggests softer phrasings; the user decides.
 */
class SafeKeysIme : InputMethodService() {


    private var analysisEnabled = true
    private var hebrew = true
    private var shift = false
    private var dismissed = false

    private var keysContainer: LinearLayout? = null
    private var warningStrip: LinearLayout? = null
    private var warningText: TextView? = null
    private var chipRow: LinearLayout? = null

    override fun onCreate() {
        super.onCreate()
        ClassifierProvider.get(this) // load the dictionary early
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_BG)
        }

        val strip = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_STRIP)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            visibility = View.GONE
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
        }
        val warning = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val close = TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(dp(12), dp(4), dp(4), dp(4))
            setOnClickListener {
                dismissed = true
                hideWarning()
            }
        }
        header.addView(warning)
        header.addView(close)

        val chips = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(0, dp(6), 0, 0)
        }

        strip.addView(header)
        strip.addView(chips)
        root.addView(strip)

        val keys = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(4), dp(2), dp(4))
        }
        root.addView(keys)

        warningStrip = strip
        warningText = warning
        chipRow = chips
        keysContainer = keys

        rebuildKeys()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        analysisEnabled = !isSensitiveField(info)
        dismissed = false
        hideWarning()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        hideWarning()
    }

    /** Never go full-screen: the strip must stay above the keys. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    // ---------- keys ----------

    private fun rebuildKeys() {
        val container = keysContainer ?: return
        container.removeAllViews()
        container.layoutDirection = if (hebrew) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR

        val rows = if (hebrew) KeyboardLayouts.HEBREW else KeyboardLayouts.ENGLISH
        for (row in rows) {
            val rowView = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = container.layoutDirection
            }
            for (label in row) {
                rowView.addView(makeKey(label, 1f))
            }
            container.addView(rowView)
        }

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = container.layoutDirection
        }
        for (label in KeyboardLayouts.BOTTOM_ROW) {
            val weight = if (label == KeyboardLayouts.KEY_SPACE) 4f else 1f
            bottom.addView(makeKey(label, weight))
        }
        container.addView(bottom)
    }

    private fun makeKey(label: String, weight: Float): Button {
        val displayed = when {
            label == KeyboardLayouts.KEY_LANG -> if (hebrew) "EN" else "עב"
            label == KeyboardLayouts.KEY_SPACE -> if (hebrew) "רווח" else "space"
            !hebrew && shift && label.length == 1 && label[0].isLetter() -> label.uppercase()
            else -> label
        }
        return Button(this).apply {
            text = displayed
            isAllCaps = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setTextColor(COLOR_KEY_TEXT)
            setBackgroundColor(
                if (label == KeyboardLayouts.KEY_SHIFT && shift) COLOR_KEY_ACTIVE else COLOR_KEY,
            )
            minHeight = 0
            minimumHeight = 0
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, dp(48), weight).apply {
                setMargins(dp(2), dp(3), dp(2), dp(3))
            }
            setOnClickListener { onKey(label) }
        }
    }

    private fun onKey(label: String) {
        val ic = currentInputConnection ?: return
        when (label) {
            KeyboardLayouts.KEY_BACKSPACE -> ic.deleteSurroundingText(1, 0)
            KeyboardLayouts.KEY_SHIFT -> {
                shift = !shift
                rebuildKeys()
            }
            KeyboardLayouts.KEY_LANG -> {
                hebrew = !hebrew
                shift = false
                rebuildKeys()
            }
            KeyboardLayouts.KEY_ENTER -> {
                dismissed = false
                hideWarning()
                if (!sendDefaultEditorAction(true)) {
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
                }
            }
            KeyboardLayouts.KEY_SPACE -> commitAndAnalyze(" ")
            else -> {
                val text = if (!hebrew && shift) label.uppercase() else label
                commitAndAnalyze(text)
                if (shift && !hebrew) {
                    shift = false
                    rebuildKeys()
                }
            }
        }
    }

    private fun commitAndAnalyze(text: String) {
        currentInputConnection?.commitText(text, 1)
        if (text in KeyboardLayouts.ANALYSIS_TRIGGERS) analyzeCurrentSentence()
    }

    // ---------- analysis ----------

    private fun analyzeCurrentSentence() {
        if (!analysisEnabled) return
        val settings = AppState.settings.value
        // Consent, Incognito and the keyboard switch in settings.
        if (!MonitoringRules.isActive(settings, Layer.KEYBOARD, null, System.currentTimeMillis())) {
            hideWarning()
            return
        }
        val before = textBeforeCursor()
        if (before.isEmpty() || before.isBlank()) {
            dismissed = false
            hideWarning()
            return
        }
        // A finished sentence starts a fresh analysis, so an old dismissal does not carry over.
        if (before.last().isSentenceEnd()) dismissed = false

        val sentence = currentSentence(before)
        val detection = ClassifierProvider.get(this).classify(sentence)
        val threshold = Escalation.effectiveThreshold(detection, settings.threshold)
        if (!dismissed && detection.isAlert(threshold)) {
            if (warningStrip?.visibility != View.VISIBLE) {
                AppState.recordAlert(StatSource.KEYBOARD, detection.severity)
            }
            showWarning(detection)
        } else {
            hideWarning()
        }
    }

    private fun showWarning(detection: Detection) {
        val strip = warningStrip ?: return
        val message = warningText ?: return
        val chips = chipRow ?: return

        val selfHarm = Category.SELF_HARM in detection.categories
        message.text = when {
            selfHarm -> "נראה שאתה עובר רגע קשה. אתה לא לבד, ואפשר לדבר עם מישהו עכשיו."
            Category.SEXUAL in detection.categories -> "בטוח שאתה רוצה לשלוח? הודעה כזו עלולה לפגוע במישהו."
            else -> "בטוח שאתה רוצה לשלוח?"
        }

        chips.removeAllViews()
        for (suggestion in SoftenSuggestions.forDetection(detection)) {
            chips.addView(chip(suggestion, COLOR_CHIP) { replaceCurrentSentence(suggestion) })
        }
        if (selfHarm) {
            // Help, not a rewrite. Both only open screens; nothing is called or sent.
            chips.addView(chip("לדבר עם ער\"ן 1201", COLOR_HELP) {
                HelpActions.dial(this, Helpline.ERAN.number)
            })
            chips.addView(chip("עזרה עכשיו", COLOR_HELP) {
                startActivity(DangerActivity.intent(this, detection.categories, outgoing = true))
            })
        }
        chips.visibility = if (chips.childCount > 0) View.VISIBLE else View.GONE
        strip.visibility = View.VISIBLE
    }

    private fun chip(label: String, color: Int, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        gravity = Gravity.CENTER
        setBackgroundColor(color)
        setPadding(dp(8), dp(6), dp(8), dp(6))
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(dp(3), 0, dp(3), 0)
        }
        setOnClickListener { onClick() }
    }

    private fun hideWarning() {
        warningStrip?.visibility = View.GONE
        chipRow?.removeAllViews()
    }

    /** Replaces the sentence being typed with a softer phrasing picked by the user. */
    private fun replaceCurrentSentence(replacement: String) {
        val ic = currentInputConnection ?: return
        val before = textBeforeCursor()
        val sentence = currentSentence(before)
        val leading = sentence.takeWhile { it.isWhitespace() }
        ic.deleteSurroundingText(sentence.length, 0)
        ic.commitText(leading + replacement, 1)
        dismissed = true
        hideWarning()
    }

    private fun textBeforeCursor(): String =
        currentInputConnection?.getTextBeforeCursor(MAX_CONTEXT_CHARS, 0)?.toString().orEmpty()

    private fun currentSentence(before: String): String {
        val idx = before.indexOfLast { it.isSentenceEnd() }
        return before.substring(idx + 1)
    }

    private fun Char.isSentenceEnd(): Boolean = this == '.' || this == '!' || this == '?' || this == '\n'

    /** Password, number, phone, email and URI fields are never analysed. */
    private fun isSensitiveField(info: EditorInfo?): Boolean {
        val type = info?.inputType ?: return false
        val cls = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION
        if (cls == InputType.TYPE_CLASS_NUMBER ||
            cls == InputType.TYPE_CLASS_PHONE ||
            cls == InputType.TYPE_CLASS_DATETIME
        ) return true
        if (cls == InputType.TYPE_CLASS_TEXT) {
            return variation in SENSITIVE_TEXT_VARIATIONS
        }
        return false
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    companion object {
        private const val MAX_CONTEXT_CHARS = 400

        private val SENSITIVE_TEXT_VARIATIONS = setOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_URI,
        )

        private val COLOR_BG = Color.parseColor("#1E1E22")
        private val COLOR_STRIP = Color.parseColor("#3B2E1F")
        private val COLOR_KEY = Color.parseColor("#33333B")
        private val COLOR_KEY_ACTIVE = Color.parseColor("#5A5A66")
        private val COLOR_KEY_TEXT = Color.WHITE
        private val COLOR_CHIP = Color.parseColor("#4E6E58")
        private val COLOR_HELP = Color.parseColor("#2F4A7A")
    }
}
