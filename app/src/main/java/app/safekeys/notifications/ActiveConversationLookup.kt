package app.safekeys.notifications

/**
 * Maps a host app package to the hashed conversation id the server already uses for that chat.
 * In memory only; aligns with the server window TTL (15 minutes).
 */
object ActiveConversationLookup {
    private const val WINDOW_TTL_MS = 15 * 60 * 1000L
    private val byPackage = LinkedHashMap<String, Entry>()

    private data class Entry(val conversationId: String, val lastSeen: Long)

    @Synchronized
    fun remember(packageName: String, conversationId: String, now: Long = System.currentTimeMillis()) {
        byPackage.remove(packageName)
        byPackage[packageName] = Entry(conversationId, now)
        trim(now)
    }

    @Synchronized
    fun resolve(packageName: String, now: Long = System.currentTimeMillis()): String? {
        trim(now)
        val entry = byPackage[packageName] ?: return null
        return if (now - entry.lastSeen <= WINDOW_TTL_MS) entry.conversationId else null
    }

    @Synchronized
    private fun trim(now: Long) {
        val expired = byPackage.filterValues { now - it.lastSeen > WINDOW_TTL_MS }.keys
        expired.forEach { byPackage.remove(it) }
        val overflow = byPackage.size - MAX_ENTRIES
        if (overflow > 0) {
            byPackage.keys.take(overflow).forEach { byPackage.remove(it) }
        }
    }

    private const val MAX_ENTRIES = 50
}