package app.safekeys.keyboard

import app.safekeys.notifications.ActiveConversationLookup
import app.safekeys.notifications.ConversationIds

/** Resolves the server conversation id for outgoing drafts in a host app. */
object OutgoingConversationIds {
    fun resolve(packageName: String, now: Long = System.currentTimeMillis()): String =
        ActiveConversationLookup.resolve(packageName, now)
            ?: ConversationIds.of(ConversationIds.key(packageName, ""))
}