package app.safekeys.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.safekeys.R
import app.safekeys.alerts.AlertActivity
import app.safekeys.alerts.DangerActivity
import app.safekeys.detection.Detection
import app.safekeys.detection.IncomingAdvisor
import app.safekeys.detection.Severity

/**
 * Builds the SafeKeys alert for a conversation.
 *  - LOW  -> quiet channel (no sound, no heads-up)
 *  - MEDIUM / HIGH -> alert channel (heads-up)
 * One notification per conversation; new messages update it with a count.
 * The lock screen shows a generic version without the sender's name.
 */
object AlertNotifier {
    const val CHANNEL_QUIET = "safekeys_quiet"
    const val CHANNEL_ALERT = "safekeys_alerts"

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_QUIET, "התראות שקטות", NotificationManager.IMPORTANCE_LOW).apply {
                description = "הודעות עם עלבון או קללה"
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERT, "התראות חשובות", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "בריונות חוזרת, איומים, סחיטה ומצבי סכנה"
            },
        )
    }

    /**
     * @param fullScreen urgent HIGH alert: open the help screen as a full-screen intent
     *   (full screen when the phone is locked / screen off, heads-up while it is in use).
     */
    fun show(context: Context, info: ConversationInfo, loud: Boolean, fullScreen: Boolean = false) {
        if (!canPost(context)) return
        ensureChannels(context)

        val advice = IncomingAdvisor.forDetection(
            Detection(info.severity, 1f, info.categories, emptyList()),
        )
        val title = titleFor(info)
        val body = if (info.count > 1) {
            "${advice.headline}\n(${info.count} הודעות כאלה בשיחה הזו)"
        } else {
            advice.headline
        }

        val channel = if (info.severity == Severity.LOW) CHANNEL_QUIET else CHANNEL_ALERT
        val id = ConversationIds.notificationId(info.conversationId)

        val publicVersion = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle("SafeKeys")
            .setContentText("התקבלה הודעה שכדאי להסתכל עליה")
            .build()

        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(title)
            .setContentText(advice.headline)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(
                if (info.severity == Severity.LOW) NotificationCompat.PRIORITY_LOW
                else NotificationCompat.PRIORITY_HIGH,
            )
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setOnlyAlertOnce(!loud)
            // setOnlyAlertOnce only affects updates; setSilent also keeps a first post quiet.
            .setSilent(!loud)
            .setAutoCancel(true)
            .setNumber(info.count)
            .setContentIntent(screenIntent(context, info.conversationId, AlertActivity.SECTION_OVERVIEW, id))
            .addAction(0, "תגובות מוצעות",
                screenIntent(context, info.conversationId, AlertActivity.SECTION_REPLIES, id))
            .addAction(0, "שמירת ראיה",
                screenIntent(context, info.conversationId, AlertActivity.SECTION_EVIDENCE, id))

        if (info.severity == Severity.HIGH) {
            val help = dangerIntent(context, info, id)
            builder.addAction(0, "עזרה", help)
            if (fullScreen && loud && canUseFullScreenIntent(context)) {
                builder.setFullScreenIntent(help, true)
            }
        } else {
            builder.addAction(0, "אל תציג לשיחה הזו", muteIntent(context, info.conversationId, id))
        }

        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (e: SecurityException) {
            // Notification permission was revoked between the check and the call.
        }
    }

    /** Short alert title, shared by the notification and the chat overlay. */
    fun titleFor(info: ConversationInfo): String = when (info.severity) {
        Severity.HIGH -> "הודעה מדאיגה מ-${info.sender}"
        Severity.MEDIUM -> "${info.sender} פוגע בך ב${info.appLabel}"
        else -> "הודעה לא נעימה מ-${info.sender}"
    }

    fun cancel(context: Context, conversationId: String) {
        NotificationManagerCompat.from(context).cancel(ConversationIds.notificationId(conversationId))
    }

    fun canPost(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    private fun screenIntent(context: Context, conversationId: String, section: Int, id: Int): PendingIntent {
        val intent = Intent(context, AlertActivity::class.java)
            .putExtra(AlertActivity.EXTRA_CONVERSATION_ID, conversationId)
            .putExtra(AlertActivity.EXTRA_SECTION, section)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, id * 10 + section, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Android 14+ lets the user turn full-screen alerts off per app. */
    fun canUseFullScreenIntent(context: Context): Boolean =
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        } else {
            true
        }

    private fun dangerIntent(context: Context, info: ConversationInfo, id: Int): PendingIntent =
        PendingIntent.getActivity(
            context, id * 10 + 9,
            DangerActivity.intent(context, info.categories, info.conversationId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun muteIntent(context: Context, conversationId: String, id: Int): PendingIntent {
        val intent = Intent(context, AlertActionReceiver::class.java)
            .setAction(AlertActionReceiver.ACTION_MUTE)
            .putExtra(AlertActivity.EXTRA_CONVERSATION_ID, conversationId)
        return PendingIntent.getBroadcast(
            context, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
