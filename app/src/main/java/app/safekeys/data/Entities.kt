package app.safekeys.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** Single-row settings table (id = 0). */
@Entity(tableName = "settings")
data class AppSettings(
    @PrimaryKey val id: Int = 0,
    /** Version of the consent screen the user accepted; 0 = not yet. */
    val consentVersion: Int = 0,
    /** Alerts are shown only when the detection confidence is at least this value. */
    val threshold: Float = 0.5f,
    val keyboardEnabled: Boolean = true,
    val notificationLayerEnabled: Boolean = true,
    val screenLayerEnabled: Boolean = true,
    val overlayEnabled: Boolean = true,
    /** Comma-separated app keys, see [MonitoredAppKeys]. */
    val monitoredApps: String = MonitoredAppKeys.ALL.joinToString(","),
    /** Monitoring is paused while now < incognitoUntil. Long.MAX_VALUE = until turned off. */
    val incognitoUntil: Long = 0L,
    /** For chat apps whose language direction differs from the phone's. */
    val flipChatSides: Boolean = false,
    /**
     * Opt-in: incoming messages (never keyboard text) are sent, redacted, to the SafeKeys server for analysis.
     * Off by default. Turning it off stops sending at once.
     */
    @ColumnInfo(defaultValue = "0")
    val serverAnalysisEnabled: Boolean = false,
) {
    val monitoredAppSet: Set<String>
        get() = monitoredApps.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
}

/** A muted conversation: only the one-way hash of "app | chat title" is stored. */
@Entity(tableName = "muted_conversations")
data class MutedConversation(
    @PrimaryKey val conversationId: String,
    val mutedAt: Long,
)

/**
 * Anonymous daily count: how many alerts of each level came from each source.
 * No text, no names, no conversation ids.
 */
@Entity(tableName = "daily_stats", primaryKeys = ["day", "source", "severity"])
data class DailyStat(
    /** yyyy-MM-dd */
    val day: String,
    val source: Int,
    val severity: Int,
    val count: Int,
)

object StatSource {
    const val KEYBOARD = 0
    const val NOTIFICATIONS = 1
    const val SCREEN = 2
}

object MonitoredAppKeys {
    const val WHATSAPP = "whatsapp"
    const val WHATSAPP_BUSINESS = "whatsapp_business"
    const val TELEGRAM = "telegram"
    const val INSTAGRAM = "instagram"
    const val SMS = "sms"

    val ALL = listOf(WHATSAPP, WHATSAPP_BUSINESS, TELEGRAM, INSTAGRAM, SMS)

    val LABELS = mapOf(
        WHATSAPP to "וואטסאפ",
        WHATSAPP_BUSINESS to "וואטסאפ עסקי",
        TELEGRAM to "טלגרם",
        INSTAGRAM to "אינסטגרם",
        SMS to "הודעות SMS",
    )
}
