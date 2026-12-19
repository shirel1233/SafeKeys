package app.safekeys.keyboard

object KeyboardLayouts {
    const val KEY_BACKSPACE = "⌫"
    const val KEY_SHIFT = "⇧"
    const val KEY_LANG = "LANG"
    const val KEY_ENTER = "ENTER"
    const val KEY_SPACE = "SPACE"
    const val KEY_SYMBOLS = "SYMBOLS"
    const val KEY_LETTERS = "LETTERS"
    const val KEY_SYMBOL_PAGE = "SYMBOL_PAGE"

    val NUMBERS = "1234567890".map(Char::toString)

    // Rows are listed in visual order, from left to right, in both languages.
    val HEBREW = listOf(
        listOf("ק", "ר", "א", "ט", "ו", "ן", "ם", "פ"),
        listOf("ש", "ד", "ג", "כ", "ע", "י", "ח", "ל", "ך", "ף"),
        listOf("ז", "ס", "ב", "ה", "נ", "מ", "צ", "ת", "ץ", KEY_BACKSPACE),
    )

    val ENGLISH = listOf(
        "qwertyuiop".map(Char::toString),
        "asdfghjkl".map(Char::toString),
        listOf(KEY_SHIFT) + "zxcvbnm".map(Char::toString) + KEY_BACKSPACE,
    )

    val SYMBOLS_FIRST = listOf(
        listOf("+", "×", "÷", "=", "/", "_", "<", ">", "[", "]"),
        listOf("!", "@", "#", "₪", "%", "^", "&", "*", "(", ")"),
        listOf(KEY_SYMBOL_PAGE, "-", "'", "\"", ":", ";", ",", "?", KEY_BACKSPACE),
    )

    val SYMBOLS_SECOND = listOf(
        listOf("`", "~", "\\", "|", "{", "}", "€", "£", "¥", "$"),
        listOf("°", "•", "○", "●", "□", "■", "♠", "♡", "◇", "♣"),
        listOf(KEY_SYMBOL_PAGE, "☆", "▪", "¤", "«", "»", "¡", "¿", KEY_BACKSPACE),
    )

    val BOTTOM_ROW = listOf(KEY_SYMBOLS, KEY_LANG, ",", KEY_SPACE, ".", KEY_ENTER)
    val SYMBOLS_BOTTOM_ROW = listOf(KEY_LETTERS, KEY_LANG, ",", KEY_SPACE, ".", KEY_ENTER)
    val ANALYSIS_TRIGGERS = setOf(" ", ".", "!", "?", "\n")
}
