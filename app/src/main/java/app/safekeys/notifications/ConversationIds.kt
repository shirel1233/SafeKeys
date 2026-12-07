package app.safekeys.notifications

import java.security.MessageDigest

/**
 * Turns "package|conversation name" into a short one-way hash.
 * Only the hash is used as a key in memory and in preferences, never the contact name.
 */
object ConversationIds {
    /** Raw key, used only in memory before hashing. */
    fun key(packageName: String, conversationTitle: String): String =
        packageName + "|" + conversationTitle.trim()

    fun of(conversationKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(conversationKey.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    /** Stable notification id for a conversation. */
    fun notificationId(conversationId: String): Int = conversationId.hashCode()
}
