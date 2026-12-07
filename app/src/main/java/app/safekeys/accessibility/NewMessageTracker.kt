package app.safekeys.accessibility

/**
 * Decides which visible incoming messages are NEW (arrived while the chat is open).
 *
 *  - When a chat is opened (window change or different conversation) there is a short
 *    grace period: everything already on screen is remembered silently. Those messages
 *    were either old or already handled by the notification layer.
 *  - After that, an unseen message near the bottom of the screen is new.
 *    Unseen messages in the upper half come from scrolling up and are only remembered.
 *  - Only hashes are kept, in memory, with a size limit.
 */
class NewMessageTracker(
    private val graceMs: Long = 1_500L,
    private val maxPerConversation: Int = 300,
    private val maxConversations: Int = 30,
) {
    private val seen = LinkedHashMap<String, LinkedHashSet<Int>>()
    private var current: String? = null
    private var graceUntil = Long.MIN_VALUE

    /** Call when the monitored app switches screens (e.g. a chat is opened). */
    @Synchronized
    fun onWindowChanged(now: Long) {
        graceUntil = now + graceMs
    }

    @Synchronized
    fun process(
        conversationId: String,
        messages: List<VisibleMessage>,
        screenHeight: Int,
        now: Long,
    ): List<VisibleMessage> {
        if (conversationId != current) {
            current = conversationId
            graceUntil = now + graceMs
        }

        val set = seen.remove(conversationId) ?: LinkedHashSet()
        seen[conversationId] = set
        while (seen.size > maxConversations) seen.remove(seen.keys.first())

        val unseen = messages.filter { set.add(it.fingerprint) }
        while (set.size > maxPerConversation) set.remove(set.first())

        if (now < graceUntil) return emptyList()
        return unseen.filter { it.bottom >= screenHeight / 2 }
    }

    @Synchronized
    fun clear() {
        seen.clear()
        current = null
        graceUntil = Long.MIN_VALUE
    }
}
