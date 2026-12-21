package app.safekeys.detection

/**
 * Severity levels:
 *  LOW    - curse / insult: quiet notification
 *  MEDIUM - repeated bullying, humiliation, pressure: prominent alert + suggested replies
 *  HIGH   - threats, extortion (incl. sexual), sexual requests, self-harm: full-screen help
 */
enum class Severity(val rank: Int) { NONE(0), LOW(1), MEDIUM(2), HIGH(3) }

/** SEXUAL covers sexual requests, sending/asking for intimate photos and grooming patterns. */
enum class Category { INSULT, HUMILIATION, PRESSURE, THREAT, EXTORTION, SEXUAL, SELF_HARM }

/**
 * Result of analysing a piece of text.
 * Only dictionary labels / pattern labels are kept in [matchedTerms] - never the user's text.
 */
data class Detection(
    val severity: Severity,
    val confidence: Float,
    val categories: Set<Category>,
    val matchedTerms: List<String>,
    /** Server only: up to 3 Hebrew reply suggestions, as returned (filled from [SoftenSuggestions] if fewer). */
    val suggestions: List<String> = emptyList(),
    /** Server only: HIGH with the emergency flag. Shown together with [hotlines]. */
    val emergency: Boolean = false,
    /** Server only: hotlines to show on the help screen (105, 1201, 100, 101). */
    val hotlines: List<String> = emptyList(),
    /** Server only: the same person kept doing it. Shown as one extra line, and the alert is louder. */
    val escalation: Boolean = false,
    /** True when the result came from the server (merged), so the server's own bands apply. */
    val fromServer: Boolean = false,
) {
    /** True when the detection is strong enough to show a warning. */
    fun isAlert(threshold: Float): Boolean =
        severity != Severity.NONE && confidence >= threshold

    companion object {
        val NONE = Detection(Severity.NONE, 0f, emptySet(), emptyList())
    }
}

/**
 * Swappable classifier. The rule engine implements it today;
 * a TFLite model can implement it later without changing the UI.
 */
interface AbuseClassifier {
    fun classify(text: String): Detection
}
