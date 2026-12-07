package app.safekeys.alerts

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import app.safekeys.notifications.ConversationInfo

/** Actions shared by the alert screen, the help screen and the keyboard. */
object HelpActions {

    /** ACTION_DIAL only opens the dialer with the number; the user decides whether to call. */
    fun dial(context: Context, number: String) {
        context.startActivity(
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** The user picks the recipient in the system share sheet. */
    fun shareText(context: Context, text: String) {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(
            Intent.createChooser(send, "למי לשלוח?").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun copy(context: Context, text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("SafeKeys", text))
        // Android 13+ shows its own confirmation.
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "הועתק", Toast.LENGTH_SHORT).show()
    }

    /** Opens the chat through the original app's notification intent, or launches the app. */
    fun openConversation(context: Context, info: ConversationInfo) {
        val pi = info.openConversation
        if (pi != null) {
            try {
                val options = if (Build.VERSION.SDK_INT >= 34) {
                    ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                        )
                        .toBundle()
                } else {
                    null
                }
                pi.send(context, 0, null, null, null, null, options)
                return
            } catch (e: PendingIntent.CanceledException) {
                // The chat notification is gone; fall back to opening the app.
            }
        }
        val launch = context.packageManager.getLaunchIntentForPackage(info.packageName)
        if (launch != null) {
            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            Toast.makeText(context, "לא הצלחתי לפתוח את ${info.appLabel}", Toast.LENGTH_SHORT).show()
        }
    }
}
