package app.safekeys.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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

    @Query("SELECT * FROM trusted_adults ORDER BY addedAt")
    abstract fun trustedAdults(): List<TrustedAdult>

    @Upsert
    abstract fun saveTrustedAdult(adult: TrustedAdult)

    @Query("DELETE FROM trusted_adults WHERE phone = :phone")
    abstract fun removeTrustedAdult(phone: String)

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
    entities = [AppSettings::class, MutedConversation::class, DailyStat::class, TrustedAdult::class],
    version = 3,
    exportSchema = false,
)
abstract class SafeKeysDatabase : RoomDatabase() {
    abstract fun dao(): SafeKeysDao

    companion object {
        /** Version 2 adds the trusted adults; settings and statistics are kept. */
        /** Version 3 adds the opt-in switch for server analysis. Existing settings keep it off. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `settings` ADD COLUMN `serverAnalysisEnabled` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `trusted_adults` " +
                        "(`phone` TEXT NOT NULL, `name` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`phone`))",
                )
            }
        }
    }
}
