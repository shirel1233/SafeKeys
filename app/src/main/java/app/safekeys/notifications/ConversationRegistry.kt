package app.safekeys.notifications

import android.app.PendingIntent
import app.safekeys.detection.Category
import app.safekeys.detection.Severity

/** Details needed by the alert screen. Never contains message text. */
data class ConversationInfo(
    val conversationId: String,
    val packageName: String,
    val appLabel: String,
    val sender: String,
    val severity: Severity,
    val categories: Set<Category>,
    val count: Int,
    val lastFlaggedAt: Long,
    /** The original app's "open chat" intent, so the user can jump back to the conversation. */
    val openConversation: PendingIntent?,
    /** Server suggestions (Hebrew, as returned), in memory only. Empty for local results. */
    val suggestions: List<String> = emptyList(),
    /** The server saw the same kind of message repeatedly: shown as one extra line. */
    val escalated: Boolean = false,
)

/**
 * In-memory only (cleared when the process dies). Nothing here is written to disk.
 */
object ConversationRegistry {
    private const val MAX_ENTRIES = 50
    private val map = LinkedHashMap<String, ConversationInfo>()

    @Synchronized
    fun put(info: ConversationInfo) {
        map.remove(info.conversationId)
        map[info.conversationId] = info
        while (map.size > MAX_ENTRIES) map.remove(map.keys.first())
    }

    @Synchronized
    fun get(conversationId: String): ConversationInfo? = map[conversationId]

    @Synchronized
    fun remove(conversationId: String) {
        map.remove(conversationId)
    }
}
