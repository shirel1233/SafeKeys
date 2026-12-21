package app.safekeys.incognito

import app.safekeys.detection.ClassifierProvider
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.safekeys.MainActivity
import app.safekeys.R
import app.safekeys.data.AppState
import app.safekeys.data.MonitoringRules
import app.safekeys.notifications.AlertNotifier
import java.text.DateFormat
import java.util.Date

/**
 * Incognito: pauses all monitoring (keyboard, notifications, open chat) for a while.
 * A small ongoing notification shows that it is on and lets the user end it.
 */
object Incognito {
    private const val CHANNEL = "safekeys_incognito"
    private const val NOTIFICATION_ID = 7001

    val DURATIONS: List<Pair<String, Long?>> = listOf(
        "30 דקות" to 30 * 60_000L,
        "שעה" to 60 * 60_000L,
        "3 שעות" to 3 * 60 * 60_000L,
        "עד שאכבה" to null,
    )

    fun isOn(now: Long = System.currentTimeMillis()): Boolean =
        MonitoringRules.isIncognito(AppState.settings.value, now)

    fun start(context: Context, durationMs: Long?) {
        val until = MonitoringRules.incognitoEnd(System.currentTimeMillis(), durationMs)
        AppState.update { it.copy(incognitoUntil = until) }
        // Incognito sends nothing, and the server forgets what it has for the known conversations.
        ClassifierProvider.hybrid(context).resetAllKnown()
        showNotification(context, until, durationMs)
        refreshTile(context)
    }

    fun stop(context: Context) {
        AppState.update { it.copy(incognitoUntil = 0L) }
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        refreshTile(context)
    }

    fun untilText(until: Long): String =
        if (until == Long.MAX_VALUE) "עד שתכבי" else "עד " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(until))

    private fun showNotification(context: Context, until: Long, durationMs: Long?) {
        if (!AlertNotifier.canPost(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "מצב פרטי", NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getBroadcast(
            context, 0, Intent(context, IncognitoStopReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_incognito)
            .setColor(AlertNotifier.BRAND_COLOR)
            .setContentTitle("SafeKeys במצב פרטי")
            .setContentText("הבדיקה מושהית ${untilText(until)}")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
            .addAction(0, "להפעיל שוב", stop)
        if (durationMs != null) builder.setTimeoutAfter(durationMs)
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        } catch (e: SecurityException) {
            // Notifications are off; Incognito still works.
        }
    }

    private fun refreshTile(context: Context) {
        TileService.requestListeningState(context, ComponentName(context, IncognitoTileService::class.java))
    }
}

/** "Back to monitoring" button on the Incognito notification. */
class IncognitoStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Incognito.stop(context)
    }
}
