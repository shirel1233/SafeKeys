package app.safekeys.keyboard

/** Key labels. Special keys use the constants below; everything else is typed text. */
object KeyboardLayouts {
    const val KEY_SHIFT = "⇧"
    const val KEY_BACKSPACE = "⌫"
    const val KEY_LANG = "EN"
    const val KEY_SPACE = "SPACE"
    const val KEY_ENTER = "ENTER"

    /** Israeli standard layout, one list per visual row (read right-to-left). */
    val HEBREW: List<List<String>> = listOf(
        listOf("/", "'", "ק", "ר", "א", "ט", "ו", "ן", "ם", "פ"),
        listOf("ש", "ד", "ג", "כ", "ע", "י", "ח", "ל", "ך", "ף"),
        listOf("ז", "ס", "ב", "ה", "נ", "מ", "צ", "ת", "ץ", KEY_BACKSPACE),
    )

    val ENGLISH: List<List<String>> = listOf(
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        listOf(KEY_SHIFT, "z", "x", "c", "v", "b", "n", "m", KEY_BACKSPACE),
    )

    val BOTTOM_ROW: List<String> = listOf(KEY_LANG, ",", KEY_SPACE, ".", KEY_ENTER)

    /** Characters that end a "word" and trigger analysis of the current sentence. */
    val ANALYSIS_TRIGGERS: Set<String> = setOf(" ", ".", ",", "!", "?", "\n")
}
