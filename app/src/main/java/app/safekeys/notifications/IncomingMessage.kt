package app.safekeys.notifications

import android.app.Notification
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat

/** One incoming message, kept in memory only while it is analysed. */
data class IncomingMessage(
    val packageName: String,
    val conversationKey: String,
    val sender: String,
    val text: String,
    /** Used only to skip duplicates when the app re-posts the same notification. */
    val fingerprint: Int,
)

object IncomingMessageExtractor {

    /**
     * Reads the newest incoming message from a chat notification.
     * Returns null for summaries, ongoing notifications and messages the user sent.
     */
    fun extract(sbn: StatusBarNotification): IncomingMessage? {
        val n = sbn.notification ?: return null
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        if (sbn.isOngoing) return null

        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()

        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val last = style?.messages?.lastOrNull()

        val text: String
        val sender: String
        val conversationName: String
        val timestamp: Long

        if (style != null && last != null) {
            // In MessagingStyle a message without a person was sent by the device owner.
            val person = last.person ?: return null
            text = last.text?.toString().orEmpty()
            sender = person.name?.toString() ?: title
            conversationName = style.conversationTitle?.toString() ?: title
            timestamp = last.timestamp
        } else {
            text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
            sender = title
            conversationName = title
            timestamp = 0L
        }

        if (text.isBlank()) return null

        // Same key format as the accessibility layer (app | chat title), so both layers
        // share one conversation in the alert policy.
        val conversationKey = ConversationIds.key(sbn.packageName, conversationName)
        val fingerprint = (conversationKey + "|" + timestamp + "|" + text).hashCode()
        return IncomingMessage(sbn.packageName, conversationKey, sender, text, fingerprint)
    }
}
