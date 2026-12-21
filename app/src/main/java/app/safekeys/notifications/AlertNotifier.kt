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
import app.safekeys.detection.Category
import app.safekeys.detection.Severity

/** Builds one SafeKeys notification per conversation. */
object AlertNotifier {
    /** Same purple as the app screens. */
    const val BRAND_COLOR = 0xFF642B87.toInt()

    const val CHANNEL_QUIET = "safekeys_quiet"
    const val CHANNEL_ALERT = "safekeys_alerts"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_QUIET, "התראות שקטות", NotificationManager.IMPORTANCE_LOW).apply {
                description = "הודעות עם עלבון או קללה"
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERT, "התראות חשובות", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "בריונות חוזרת, איומים, סחיטה ומצבי סכנה"
            },
        )
    }

    fun show(
        context: Context,
        info: ConversationInfo,
        loud: Boolean,
        fullScreen: Boolean = false,
        latestCategories: Set<Category> = info.categories,
    ) {
        if (!canPost(context)) return
        ensureChannels(context)

        val headline = headlineFor(latestCategories)
        val body = if (info.count > 1) {
            "$headline\n(${info.count} הודעות שסומנו בשיחה הזו)"
        } else {
            headline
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
            .setContentTitle(titleFor(info))
            .setContentText(headline)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(
                if (info.severity == Severity.LOW) NotificationCompat.PRIORITY_LOW
                else NotificationCompat.PRIORITY_HIGH,
            )
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setOnlyAlertOnce(!loud)
            .setSilent(!loud)
            .setAutoCancel(true)
            .setNumber(info.count)
            .setColor(BRAND_COLOR)
            // Danger opens the help screen itself; anything else opens the short overview.
            .setContentIntent(
                if (info.severity == Severity.HIGH) dangerIntent(context, info, id)
                else screenIntent(context, info.conversationId, AlertActivity.SECTION_OVERVIEW, id),
            )
            .addAction(0, "מה לענות",
                screenIntent(context, info.conversationId, AlertActivity.SECTION_REPLIES, id))
            .addAction(0, "לשמור הוכחה",
                screenIntent(context, info.conversationId, AlertActivity.SECTION_EVIDENCE, id))

        if (info.severity == Severity.HIGH) {
            val help = dangerIntent(context, info, id)
            builder.addAction(0, "עזרה", help)
            if (fullScreen && loud && canUseFullScreenIntent(context)) {
                builder.setFullScreenIntent(help, true)
            }
        } else {
            builder.addAction(0, "להשתיק", muteIntent(context, info.conversationId, id))
        }

        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
            // The notification permission may have changed since canPost().
        }
    }

    // Use one headline when the classifier returns several categories.
    private fun headlineFor(categories: Set<Category>): String = when {
        Category.SELF_HARM in categories ->
            "ההודעה עשויה להעיד על מצוקה. את יכולה לשתף מבוגר שאת סומכת עליו."
        Category.EXTORTION in categories ->
            "ייתכן שההודעה כוללת ניסיון לסחוט אותך. את יכולה לעצור ולפנות לעזרה."
        Category.THREAT in categories ->
            "ייתכן שההודעה כוללת איום. את יכולה לפנות לעזרה."
        Category.SEXUAL in categories ->
            "ייתכן שההודעה כוללת פנייה מינית לא מתאימה. את יכולה לבחור שלא לענות."
        Category.HUMILIATION in categories ->
            "קיבלת הודעה שעלולה להרגיש משפילה. את יכולה לקחת רגע לפני שאת מגיבה."
        Category.PRESSURE in categories ->
            "נראה שמפעילים עלייך לחץ. את יכולה להחליט אם ומתי לענות."
        Category.INSULT in categories ->
            "קיבלת הודעה שעלולה לפגוע. מגיע לך שידברו אלייך בכבוד."
        else ->
            "קיבלת הודעה שכדאי לבדוק. את יכולה לבחור איך להגיב."
    }

    /** Shared by the notification and the chat overlay. */
    fun titleFor(info: ConversationInfo): String = when (info.severity) {
        Severity.HIGH -> "הודעה מדאיגה מ-${info.sender}"
        Severity.MEDIUM -> "הודעה שעלולה לפגוע מ-${info.sender} ב-${info.appLabel}"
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
