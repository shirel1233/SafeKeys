package app.safekeys.accessibility

/** A text node on screen. Coordinates are relative to the app window. */
data class ScreenNode(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val viewId: String? = null,
    val editable: Boolean = false,
    val password: Boolean = false,
    /** True when the bubble has a "sent / read" tick, i.e. the user sent it. */
    val outgoingMarker: Boolean = false,
)

data class ScreenSnapshot(
    val packageName: String,
    val width: Int,
    val height: Int,
    val rtl: Boolean,
    val nodes: List<ScreenNode>,
)

/** An incoming message visible on screen. Lives in memory only while it is analysed. */
data class VisibleMessage(
    val text: String,
    val top: Int,
    val bottom: Int,
    /** Hash of text + its occurrence index from the top; used to recognise messages already seen. */
    val fingerprint: Int,
)

data class ChatScreen(val title: String, val messages: List<VisibleMessage>)

/**
 * Finds incoming messages in an open chat, from a flat list of text nodes.
 *
 * Rules:
 *  - it is a chat screen only if there is a message input (editable field) and a title
 *  - the title is the first text in the top toolbar band
 *  - messages are between the toolbar and the input field
 *  - incoming bubbles hug the "start" side (right in Hebrew, left in English);
 *    centered texts (dates, system notices) and outgoing bubbles are skipped
 *  - password and editable fields are never read; times and date labels are skipped
 *  - WhatsApp: only its message_text views are used, and bubbles with a tick are outgoing
 */
object ChatScreenParser {

    private const val TOP_BAND = 0.14f
    private const val MIN_SIDE_GAP = 0.10f

    private val TIME = Regex(
        "^\\d{1,2}[:.]\\d{2}(\\s*(am|pm|לפנה\"צ|אחה\"צ))?$",
        RegexOption.IGNORE_CASE,
    )
    private val UNREAD = Regex(
        "^\\d+\\s+(הודעות שלא נקראו|הודעה שלא נקראה|unread messages?)$",
        RegexOption.IGNORE_CASE,
    )
    private val LABELS = setOf(
        "היום", "אתמול", "today", "yesterday",
        "הקלד הודעה", "הודעה", "message", "type a message",
    )

    private const val WA_TITLE = ":id/conversation_contact_name"
    private const val WA_MESSAGE = ":id/message_text"

    fun parse(s: ScreenSnapshot): ChatScreen? {
        val inputs = s.nodes.filter { it.editable }
        if (inputs.isEmpty()) return null
        val inputTop = inputs.minOf { it.top }
        val topBand = (s.height * TOP_BAND).toInt()

        val title = (
            s.nodes.firstOrNull { it.viewId?.endsWith(WA_TITLE) == true }?.text
                ?: s.nodes
                    .filter { !it.editable && !it.password && it.bottom <= topBand && it.text.isNotBlank() }
                    .sortedWith(compareBy({ it.top }, { if (s.rtl) -it.right else it.left }))
                    .firstOrNull()?.text
            )?.trim()
        if (title.isNullOrEmpty()) return null

        val whatsappMode = s.nodes.any { it.viewId?.endsWith(WA_MESSAGE) == true }

        val incoming = s.nodes
            .filter { n ->
                !n.editable && !n.password &&
                    n.top >= topBand && n.bottom <= inputTop &&
                    (!whatsappMode || n.viewId?.endsWith(WA_MESSAGE) == true) &&
                    !n.outgoingMarker &&
                    isMessageText(n.text) &&
                    isIncomingSide(n, s)
            }
            .sortedBy { it.top }

        val occurrences = HashMap<String, Int>()
        val messages = incoming.map { n ->
            val text = n.text.trim()
            val index = occurrences.getOrDefault(text, 0)
            occurrences[text] = index + 1
            VisibleMessage(text, n.top, n.bottom, (text + "#" + index).hashCode())
        }
        return ChatScreen(title, messages)
    }

    internal fun isMessageText(raw: String): Boolean {
        val t = raw.trim()
        if (t.length < 2) return false
        if (TIME.matches(t) || UNREAD.matches(t)) return false
        return t.lowercase() !in LABELS
    }

    internal fun isIncomingSide(n: ScreenNode, s: ScreenSnapshot): Boolean {
        val gapLeft = n.left
        val gapRight = s.width - n.right
        val towardStart = if (s.rtl) gapLeft - gapRight else gapRight - gapLeft
        return towardStart > s.width * MIN_SIDE_GAP
    }
}
