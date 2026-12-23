package app.safekeys.network

/**
 * Server-side vocabulary. Kept apart from [app.safekeys.detection.Severity] on purpose:
 * the server's LOW means "benign" (the server already ended the graph), which is NOT the
 * app's old LOW ("curse, quiet notification"). The mapping happens in [app.safekeys.detection.ServerMerge].
 */
enum class ServerSeverity { LOW, MEDIUM, HIGH }

/** Wire value for `POST /analyze` `role`. */
enum class AnalyzeMessageRole(val wire: String) {
    PEER("peer"),
    USER("user"),
}

/** A validated answer from `POST /analyze`. Only fields the app uses; unknown server fields are dropped. */
data class ServerVerdict(
    val severity: ServerSeverity,
    /** Risk score, always within 0.0..1.0 (out-of-range answers are rejected by [VerdictParser]). */
    val riskScore: Float,
    val escalation: Boolean,
    /** Raw `threat_category` value, lower-case, or null when absent. */
    val threatCategory: String?,
    /** Hebrew suggestions as returned: blank entries removed, at most 3. */
    val suggestedResponses: List<String>,
    val emergency: Boolean,
    val hotlines: List<String>,
)

/** Why a server call did not produce a verdict. Only used for fallback decisions and status, never shown. */
enum class FailureReason {
    /** Connection refused, DNS failure, no network. The request was never sent, so a single retry is safe. */
    UNREACHABLE,
    CONNECT_TIMEOUT,
    /** The request may have reached the server: never retried, because it adds to the server window. */
    READ_TIMEOUT,
    TLS,
    RATE_LIMITED,
    CLIENT_ERROR,
    SERVER_ERROR,
    MALFORMED,
    OTHER,
}

sealed class ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>()
    data class Failed(val reason: FailureReason, val httpStatus: Int? = null) : ApiResult<Nothing>()
}

/** The only door to the server. Tests use a fake; the app uses [SafeKeysApiClient]. */
interface SafeKeysApi {
    /** [text] must already be redacted on the device. [conversationId] is the app's hashed id, never a name. */
    suspend fun analyze(
        conversationId: String,
        text: String,
        role: AnalyzeMessageRole = AnalyzeMessageRole.PEER,
    ): ApiResult<ServerVerdict>

    /** Clears one conversation on the server. Never resets all conversations. */
    suspend fun reset(conversationId: String): ApiResult<Int>
}
