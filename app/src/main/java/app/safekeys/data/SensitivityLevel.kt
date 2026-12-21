package app.safekeys.data

/** The choices shown in settings; each one is a confidence threshold for [AppSettings.threshold]. */
enum class SensitivityLevel(val threshold: Float, val title: String, val description: String) {
    MORE(0.3f, "יותר התראות", "תקבלי התראה גם על חלק מההודעות שנראות כמו צחוק."),
    NORMAL(0.5f, "רגיל (מומלץ)", "תקבלי התראה על עלבונות, השפלות, לחץ ומצבי סכנה."),
    LESS(0.7f, "פחות התראות", "בלי עלבון קל בודד. רק פגיעות ברורות ומצבי סכנה.");

    companion object {
        /** Closest level for a stored value (older versions had a free slider). */
        fun of(threshold: Float): SensitivityLevel = when {
            threshold < 0.45f -> MORE
            threshold < 0.55f -> NORMAL
            else -> LESS
        }
    }
}
