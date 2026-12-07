package app.safekeys.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert

@Dao
abstract class SafeKeysDao {
    @Query("SELECT * FROM settings WHERE id = 0")
    abstract fun settings(): AppSettings?

    @Upsert
    abstract fun saveSettings(settings: AppSettings)

    @Query("SELECT conversationId FROM muted_conversations")
    abstract fun mutedIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun mute(conversation: MutedConversation)

    @Query("DELETE FROM muted_conversations")
    abstract fun clearMuted()

    @Query("INSERT OR IGNORE INTO daily_stats(day, source, severity, count) VALUES(:day, :source, :severity, 0)")
    protected abstract fun ensureStat(day: String, source: Int, severity: Int)

    @Query("UPDATE daily_stats SET count = count + 1 WHERE day = :day AND source = :source AND severity = :severity")
    protected abstract fun incrementStat(day: String, source: Int, severity: Int)

    @Transaction
    open fun recordStat(day: String, source: Int, severity: Int) {
        ensureStat(day, source, severity)
        incrementStat(day, source, severity)
    }

    @Query("SELECT * FROM daily_stats WHERE day >= :fromDay")
    abstract fun statsSince(fromDay: String): List<DailyStat>

    @Query("DELETE FROM daily_stats")
    abstract fun clearStats()

    @Query("DELETE FROM daily_stats WHERE day < :beforeDay")
    abstract fun pruneStats(beforeDay: String)
}

@Database(
    entities = [AppSettings::class, MutedConversation::class, DailyStat::class],
    version = 1,
    exportSchema = false,
)
abstract class SafeKeysDatabase : RoomDatabase() {
    abstract fun dao(): SafeKeysDao
}
