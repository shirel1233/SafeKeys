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
