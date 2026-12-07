package app.safekeys.notifications

import android.content.Context
import app.safekeys.data.AppState

/**
 * "Don't show again for this conversation". Backed by Room through [AppState];
 * only hashed conversation ids are stored.
 */
object MutedConversations {
    @Suppress("UNUSED_PARAMETER")
    fun isMuted(context: Context, conversationId: String): Boolean = AppState.isMuted(conversationId)

    @Suppress("UNUSED_PARAMETER")
    fun mute(context: Context, conversationId: String) = AppState.mute(conversationId)

    @Suppress("UNUSED_PARAMETER")
    fun clearAll(context: Context) = AppState.clearMuted()

    @Suppress("UNUSED_PARAMETER")
    fun count(context: Context): Int = AppState.mutedCount.value
}
