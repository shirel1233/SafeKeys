package app.safekeys.notifications

import android.content.Context
import app.safekeys.data.AppState
import app.safekeys.detection.ClassifierProvider

/** Process-wide alert policy, shared by the listener and (in stage 3) the accessibility service. */
object Alerts {
    @Volatile
    private var policy: AlertPolicy? = null

    fun policy(context: Context): AlertPolicy =
        policy ?: synchronized(this) {
            policy ?: run {
                val app = context.applicationContext
                AlertPolicy(
                    isMuted = { MutedConversations.isMuted(app, it) },
                    threshold = { AppState.settings.value.threshold },
                ).also { policy = it }
            }
        }

    /** Mute a conversation and remove its alert. */
    fun mute(context: Context, conversationId: String) {
        MutedConversations.mute(context, conversationId)
        policy(context).reset(conversationId)
        AlertNotifier.cancel(context, conversationId)
        // A muted conversation must not keep server memory either.
        ClassifierProvider.hybrid(context).resetConversation(conversationId)
    }
}
