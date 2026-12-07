package app.safekeys.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.safekeys.alerts.AlertActivity

/** Handles the "don't show for this conversation" notification button. */
class AlertActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_MUTE) return
        val id = intent.getStringExtra(AlertActivity.EXTRA_CONVERSATION_ID) ?: return
        Alerts.mute(context, id)
    }

    companion object {
        const val ACTION_MUTE = "app.safekeys.action.MUTE_CONVERSATION"
    }
}
