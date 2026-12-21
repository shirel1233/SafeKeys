package app.safekeys.detection

import app.safekeys.network.ServerSeverity
import app.safekeys.network.ServerVerdict

/**
 * Maps the server's answer onto the app's [Detection]. Pure and unit-tested.
 *
 * Scales differ: the server's LOW means "benign, the graph ended", so it maps to [Severity.NONE] (no alert).
 * The app's own LOW ("curse, quiet notification") only exists in the local classifier.
 */
object ServerMerge {
    /** Lowest score the server uses for MEDIUM. The user's sensitivity may only raise the bar above this. */
    const val MEDIUM_MIN_SCORE = 0.4f

    /** Lowest score for HIGH (the server's routing band). Also keeps the full-screen help rule working. */
    const val HIGH_MIN_SCORE = 0.8f

    /** Used when the server sends no hotlines for a HIGH answer. These are the backend's contract numbers. */
    val DEFAULT_HOTLINES = listOf("105", "1201", "100", "101")

    private val SAFETY_CATEGORIES = setOf(Category.THREAT, Category.EXTORTION, Category.SEXUAL, Category.SELF_HARM)

    /**
     * Server `threat_category` to app [Category]. Unknown or "none"/"humor"/"other" give no categories,
     * and the caller then uses the local categories. Categories are never invented from the suggestions.
     */
    fun categoriesFrom(serverCategory: String?): Set<Category> = when (serverCategory?.trim()?.lowercase()) {
        "bullying" -> setOf(Category.INSULT)
        "shaming" -> setOf(Category.HUMILIATION)
        "grooming", "sexual_harassment", "photo_request" -> setOf(Category.SEXUAL)
        "self_harm" -> setOf(Category.SELF_HARM)
        "threat" -> setOf(Category.THREAT)
        "extortion" -> setOf(Category.EXTORTION)
        else -> emptySet()
    }

    fun serverSeverityToApp(severity: ServerSeverity): Severity = when (severity) {
        ServerSeverity.LOW -> Severity.NONE
        ServerSeverity.MEDIUM -> Severity.MEDIUM
        ServerSeverity.HIGH -> Severity.HIGH
    }

    /**
     * Final decision for one message.
     *  - A local HIGH is never downgraded: it is returned unchanged.
     *  - Otherwise the server decides. For HIGH-category content (threat, extortion, sexual, self-harm)
     *    the stronger of the local and server severities wins.
     */
    fun merge(local: Detection, server: ServerVerdict): Detection {
        if (local.severity == Severity.HIGH) return local

        val categories = categoriesFrom(server.threatCategory).ifEmpty { local.categories }
        val serverSeverity = serverSeverityToApp(server.severity)
        val safetyCategory = local.categories.any { it in SAFETY_CATEGORIES }
        val severity = if (safetyCategory && local.severity > serverSeverity) local.severity else serverSeverity
        val fromServerDecision = severity == serverSeverity
        val confidence = if (fromServerDecision) server.riskScore else local.confidence

        return when (severity) {
            Severity.HIGH -> Detection(
                severity = Severity.HIGH,
                confidence = maxOf(confidence, HIGH_MIN_SCORE),
                categories = categories,
                matchedTerms = local.matchedTerms,
                // HIGH never takes suggestions: the help flow is shown instead.
                emergency = server.emergency,
                hotlines = server.hotlines.ifEmpty { DEFAULT_HOTLINES },
                fromServer = true,
            )
            Severity.MEDIUM -> Detection(
                severity = Severity.MEDIUM,
                confidence = confidence,
                categories = categories,
                matchedTerms = local.matchedTerms,
                suggestions = suggestionsFor(server.suggestedResponses, categories),
                escalation = server.escalation,
                fromServer = true,
            )
            else -> Detection(
                severity = Severity.NONE,
                confidence = confidence,
                categories = emptySet(),
                matchedTerms = emptyList(),
                fromServer = true,
            )
        }
    }

    /**
     * Up to three Hebrew suggestions. The server's list comes first, unchanged. Any missing slots are filled
     * from [SoftenSuggestions], and never left blank.
     */
    fun suggestionsFor(serverSuggestions: List<String>, categories: Set<Category>): List<String> {
        val fromServer = serverSuggestions.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(3)
        if (fromServer.size >= 3) return fromServer
        val byCategory = SoftenSuggestions.forDetection(Detection(Severity.MEDIUM, 0f, categories, emptyList()))
        val pool = byCategory.ifEmpty {
            SoftenSuggestions.forDetection(Detection(Severity.MEDIUM, 0f, emptySet(), emptyList()))
        }
        return (fromServer + pool.filter { it !in fromServer }).take(3)
    }
}
