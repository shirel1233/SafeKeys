package app.safekeys.network

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.annotations.SerializedName

/** Wire shape of `POST /analyze` responses. Every field is nullable: a missing field must not crash. */
internal data class AnalyzeResponseDto(
    @SerializedName("severity") val severity: String? = null,
    @SerializedName("risk_score") val riskScore: Double? = null,
    @SerializedName("escalation") val escalation: Boolean? = null,
    @SerializedName("threat_category") val threatCategory: String? = null,
    @SerializedName("suggested_responses") val suggestedResponses: List<String>? = null,
    @SerializedName("emergency") val emergency: Boolean? = null,
    @SerializedName("hotlines") val hotlines: List<String>? = null,
)

/** Wire shape of `POST /analyze` request bodies. */
internal data class AnalyzeRequestDto(
    @SerializedName("conversation_id") val conversationId: String,
    @SerializedName("text") val text: String,
    @SerializedName("role") val role: String? = null,
)

/** Turns response bodies into [ServerVerdict]. Anything unexpected returns null, which means "use the local result". */
internal object VerdictParser {
    /** The only hotlines the app will show, from the backend contract (105, 1201, 100, 101). */
    val KNOWN_HOTLINES = setOf("105", "1201", "100", "101")
    const val MAX_SUGGESTIONS = 3
    private const val MAX_SUGGESTION_CHARS = 300

    private val gson: Gson = GsonBuilder().disableHtmlEscaping().create()

    fun parseAnalyze(body: String): ServerVerdict? {
        return try {
            val dto = gson.fromJson(body, AnalyzeResponseDto::class.java) ?: return null
            val severity = parseSeverity(dto.severity) ?: return null
            val score = dto.riskScore?.takeIf { it.isFinite() && it in 0.0..1.0 } ?: return null
            ServerVerdict(
                severity = severity,
                riskScore = score.toFloat(),
                escalation = dto.escalation == true,
                threatCategory = dto.threatCategory?.trim()?.lowercase()?.takeIf { it.isNotEmpty() },
                suggestedResponses = cleanSuggestions(dto.suggestedResponses),
                emergency = dto.emergency == true,
                hotlines = dto.hotlines.orEmpty().map { it.trim() }.filter { it in KNOWN_HOTLINES }.distinct(),
            )
        } catch (e: Exception) {
            null
        }
    }

    /** `{"cleared": n}` from `POST /reset`. Returns null when the body does not match. */
    fun parseReset(body: String): Int? {
        return try {
            val obj = com.google.gson.JsonParser.parseString(body).asJsonObject
            val cleared = obj.get("cleared")?.takeIf { it.isJsonPrimitive }?.asInt
            cleared?.takeIf { it >= 0 }
        } catch (e: Exception) {
            null
        }
    }

    private fun parseSeverity(raw: String?): ServerSeverity? {
        val value = raw?.trim()?.uppercase() ?: return null
        return ServerSeverity.entries.firstOrNull { it.name == value }
    }

    private fun cleanSuggestions(raw: List<String>?): List<String> =
        raw.orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.length <= MAX_SUGGESTION_CHARS }
            .distinct()
            .take(MAX_SUGGESTIONS)
}
