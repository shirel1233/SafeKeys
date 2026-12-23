package app.safekeys.keyboard

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.inputmethodservice.InputMethodService
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.safekeys.notifications.MonitoredApps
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
import app.safekeys.detection.HybridClassifier
import app.safekeys.detection.Detection
import app.safekeys.detection.SoftenSuggestions

/**
 * Hebrew / English keyboard with an outgoing-text warning strip.
 *
 * Privacy:
 *  - The text is read only to analyse the current sentence, in memory, and is not stored on the device.
 *  - When server sending is enabled in settings, redacted drafts may be sent for analysis (same rules as incoming).
 *  - Password, number, phone, email and URI fields are never analysed.
 *  - Nothing is blocked: the strip only suggests softer phrasings; the user decides.
 */
class SafeKeysIme : InputMethodService() {


    private var analysisEnabled = true
    private var hebrew = true
    private var shift = false
    private var symbolPage = 0
    private var dismissed = false

    private val analysisScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var analysisJob: Job? = null
    private var hostPackageName: String? = null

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
            background = roundedBackground(COLOR_STRIP, 22)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { setMargins(dp(8), dp(6), dp(8), 0) }
            setPadding(dp(10), dp(4), dp(10), dp(10))
            visibility = View.GONE
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
        }
        val warning = TextView(this).apply {
            setTextColor(COLOR_STRIP_TEXT)
            textDirection = View.TEXT_DIRECTION_RTL
            setTypeface(typeface, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val close = TextView(this).apply {
            text = "✕"
            contentDescription = "סגירת הצעות"
            gravity = Gravity.CENTER
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            setTextColor(COLOR_STRIP_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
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
            setPadding(dp(5), dp(6), dp(5), dp(8))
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
        hostPackageName = info?.packageName
        analysisEnabled = !isSensitiveField(info)
        dismissed = false
        hideWarning()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        analysisJob?.cancel()
        hideWarning()
    }

    override fun onDestroy() {
        analysisScope.cancel()
        super.onDestroy()
    }

    /** Never go full-screen: the strip must stay above the keys. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    // ---------- keys ----------

    private fun rebuildKeys() {
        val container = keysContainer ?: return
        container.removeAllViews()
        container.layoutDirection = View.LAYOUT_DIRECTION_LTR

        val rows = when {
            symbolPage == 1 -> KeyboardLayouts.SYMBOLS_FIRST
            symbolPage == 2 -> KeyboardLayouts.SYMBOLS_SECOND
            hebrew -> KeyboardLayouts.HEBREW
            else -> KeyboardLayouts.ENGLISH
        }
        for ((index, row) in (listOf(KeyboardLayouts.NUMBERS) + rows).withIndex()) {
            val rowView = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = container.layoutDirection
            }
            for (label in row) {
                val weight = if (label == KeyboardLayouts.KEY_SYMBOL_PAGE) 1.5f else 1f
                rowView.addView(makeKey(label, weight, height = if (index == 0) 38 else 48))
            }
            container.addView(rowView)
        }

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = container.layoutDirection
        }
        bottom.addView(makeKey(KEY_PICK_KEYBOARD, 1.35f))
        val bottomRow = if (symbolPage == 0) KeyboardLayouts.BOTTOM_ROW else KeyboardLayouts.SYMBOLS_BOTTOM_ROW
        for (label in bottomRow) {
            val weight = when (label) {
                KeyboardLayouts.KEY_SPACE -> 4f
                KeyboardLayouts.KEY_LANG, KeyboardLayouts.KEY_ENTER,
                KeyboardLayouts.KEY_SYMBOLS, KeyboardLayouts.KEY_LETTERS -> 1.35f
                else -> 1f
            }
            bottom.addView(makeKey(label, weight))
        }
        container.addView(bottom)
    }

    private fun makeKey(label: String, weight: Float, height: Int = 48): Button {
        val displayed = when {
            label == KEY_PICK_KEYBOARD -> "⌨"
            label == KeyboardLayouts.KEY_LANG -> if (hebrew) "EN" else "עב"
            label == KeyboardLayouts.KEY_SPACE -> if (hebrew) "עברית" else "English"
            label == KeyboardLayouts.KEY_SYMBOLS -> "?123"
            label == KeyboardLayouts.KEY_LETTERS -> if (hebrew) "אבג" else "ABC"
            label == KeyboardLayouts.KEY_SYMBOL_PAGE -> "$symbolPage/2"
            label == KeyboardLayouts.KEY_ENTER -> "↵"
            !hebrew && shift && label.length == 1 && label[0].isLetter() -> label.uppercase()
            else -> label
        }
        val isActionKey = label in setOf(
            KEY_PICK_KEYBOARD,
            KeyboardLayouts.KEY_SYMBOLS, KeyboardLayouts.KEY_LETTERS, KeyboardLayouts.KEY_SYMBOL_PAGE,
            KeyboardLayouts.KEY_BACKSPACE, KeyboardLayouts.KEY_SHIFT,
            KeyboardLayouts.KEY_LANG, KeyboardLayouts.KEY_ENTER,
        )
        val accented = label == KeyboardLayouts.KEY_ENTER ||
                (label == KeyboardLayouts.KEY_SHIFT && shift)
        return Button(this).apply {
            text = displayed
            isAllCaps = false
            gravity = Gravity.CENTER
            isSingleLine = true
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (displayed.length > 1) 14f else 20f)
            setTextColor(if (accented) Color.WHITE else COLOR_KEY_TEXT)
            contentDescription = when (label) {
                KeyboardLayouts.KEY_SPACE -> if (hebrew) "רווח" else "Space"
                KeyboardLayouts.KEY_SYMBOLS -> if (hebrew) "סימנים" else "Symbols"
                KeyboardLayouts.KEY_LETTERS -> if (hebrew) "חזרה לאותיות" else "Back to letters"
                KeyboardLayouts.KEY_SYMBOL_PAGE -> if (hebrew) "החלפת דף סימנים" else "Change symbol page"
                KEY_PICK_KEYBOARD -> if (hebrew) "בחירת מקלדת" else "Choose keyboard"
                KeyboardLayouts.KEY_ENTER -> if (hebrew) "אנטר" else "Enter"
                KeyboardLayouts.KEY_BACKSPACE -> if (hebrew) "מחיקה" else "Backspace"
                KeyboardLayouts.KEY_LANG -> if (hebrew) "מעבר לאנגלית" else "Switch to Hebrew"
                KeyboardLayouts.KEY_SHIFT -> "Shift"
                else -> null
            }
            val fill = when {
                accented -> COLOR_ACCENT
                isActionKey -> COLOR_KEY_ACTION
                else -> COLOR_KEY
            }
            backgroundTintList = null
            background = roundedBackground(fill, 8)
            stateListAnimator = null
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, dp(height), weight).apply {
                setMargins(dp(2), dp(3), dp(2), dp(3))
            }
            setOnClickListener { onKey(label) }
        }
    }

    private fun onKey(label: String) {
        if (label == KEY_PICK_KEYBOARD) {
            getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
            return
        }

        when (label) {
            KeyboardLayouts.KEY_SYMBOLS -> symbolPage = 1
            KeyboardLayouts.KEY_LETTERS -> symbolPage = 0
            KeyboardLayouts.KEY_SYMBOL_PAGE -> symbolPage = if (symbolPage == 1) 2 else 1
            else -> {
                typeKey(label)
                return
            }
        }
        shift = false
        rebuildKeys()
    }

    private fun typeKey(label: String) {
        val ic = currentInputConnection ?: return
        when (label) {
            KeyboardLayouts.KEY_BACKSPACE -> {
                if (ic.deleteSurroundingText(1, 0)) {
                    analyzeCurrentSentence()
                }
            }
            KeyboardLayouts.KEY_SHIFT -> {
                shift = !shift
                rebuildKeys()
            }
            KeyboardLayouts.KEY_LANG -> {
                hebrew = !hebrew
                symbolPage = 0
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
        if (currentInputConnection?.commitText(text, 1) == true) {
            analyzeCurrentSentence()
        }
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
        // A newer sentence cancels the older analysis, so a stale warning never shows.
        analysisJob?.cancel()
        analysisJob = analysisScope.launch {
            delay(OUTGOING_DEBOUNCE_MS)
            val liveBefore = textBeforeCursor()
            val liveSentence = currentSentence(liveBefore)
            if (liveSentence.isBlank()) {
                dismissed = false
                hideWarning()
                return@launch
            }
            val detection = withContext(Dispatchers.Default) { analyzeOutgoingDraft(liveSentence) }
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
    }

    private suspend fun analyzeOutgoingDraft(sentence: String): Detection {
        val hostPkg = hostPackageName
        if (hostPkg == null) {
            return ClassifierProvider.get(this).classify(sentence)
        }
        val appKey = MonitoredApps.appKey(this, hostPkg)
        val conversationId = OutgoingConversationIds.resolve(hostPkg)
        return ClassifierProvider.hybrid(this).analyzeOutgoing(
            HybridClassifier.Outgoing(sentence, conversationId, appKey),
        ).detection
    }

    private fun showWarning(detection: Detection) {
        val strip = warningStrip ?: return
        val message = warningText ?: return
        val chips = chipRow ?: return

        val selfHarm = Category.SELF_HARM in detection.categories
        message.text = when {
            selfHarm -> "נראה שאת עוברת רגע קשה. את לא לבד, ואפשר לדבר עם מישהו עכשיו."
            Category.SEXUAL in detection.categories -> "בטוחה שאת רוצה לשלוח? הודעה כזו עלולה לפגוע במישהו."
            else -> SpannableString("✦ רוצה לנסח אחרת?").apply {
                setSpan(ForegroundColorSpan(COLOR_ACCENT), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }

        chips.removeAllViews()
        val suggestions = detection.suggestions.ifEmpty { SoftenSuggestions.forDetection(detection) }
        for (suggestion in suggestions) {
            chips.addView(chip(suggestion, COLOR_CHIP, COLOR_ACCENT, COLOR_ACCENT) { replaceCurrentSentence(suggestion) })
        }
        if (selfHarm) {
            // Help, not a rewrite. Both only open screens; nothing is called or sent.
            chips.addView(chip("לדבר עם ער\"ן 1201", COLOR_HELP_BG, COLOR_HELP_TEXT, COLOR_HELP_STROKE) {
                HelpActions.dial(this, Helpline.ERAN.number)
            })
            chips.addView(chip("עזרה עכשיו", COLOR_HELP_BG, COLOR_HELP_TEXT, COLOR_HELP_STROKE) {
                startActivity(DangerActivity.intent(this, detection.categories, outgoing = true))
            })
        }
        chips.visibility = if (chips.childCount > 0) View.VISIBLE else View.GONE
        strip.visibility = View.VISIBLE
    }

    private fun chip(
        label: String,
        fillColor: Int,
        textColor: Int,
        strokeColor: Int,
        onClick: () -> Unit,
    ) = TextView(this).apply {
        text = label
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        minimumHeight = dp(48)
        gravity = Gravity.CENTER
        background = roundedBackground(fillColor, 22, strokeColor)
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

    private fun roundedBackground(color: Int, radius: Int, strokeColor: Int? = null): RippleDrawable {
        val fill = GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (strokeColor != null) setStroke(dp(1), strokeColor)
        }
        return RippleDrawable(ColorStateList.valueOf(COLOR_PRESS), fill, null)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    companion object {
        private const val KEY_PICK_KEYBOARD = "pick_keyboard"
        private const val MAX_CONTEXT_CHARS = 400
        private const val OUTGOING_DEBOUNCE_MS = 450L

        private val SENSITIVE_TEXT_VARIATIONS = setOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_URI,
        )

        // Home-screen palette (see SafeKeysUi.kt): lilac containers, pink strip, purple accent.
        private val COLOR_BG = Color.parseColor("#F0E5FC")
        private val COLOR_STRIP = Color.parseColor("#F8E1EA")
        private val COLOR_STRIP_TEXT = Color.parseColor("#7A1542")
        private val COLOR_KEY = Color.parseColor("#FFFFFF")
        private val COLOR_KEY_ACTION = Color.parseColor("#F0E5FC")
        private val COLOR_KEY_TEXT = Color.parseColor("#302139")
        private val COLOR_ACCENT = Color.parseColor("#642B87")
        private val COLOR_CHIP = Color.parseColor("#FFFFFF")
        private val COLOR_HELP_BG = Color.parseColor("#F8E1EA")
        private val COLOR_HELP_TEXT = Color.parseColor("#7A1542")
        private val COLOR_HELP_STROKE = Color.parseColor("#E3B3C6")
        private val COLOR_PRESS = Color.parseColor("#33642B87")
    }
}
