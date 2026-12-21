package app.safekeys.data

import android.content.Context
import androidx.room.Room
import app.safekeys.detection.Severity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Process-wide state backed by Room.
 * Settings and muted ids are cached in memory so the keyboard and the services never
 * wait for the database; writes go to a single background thread.
 */
object AppState {
    private const val DB_NAME = "safekeys.db"
    private const val STATS_KEEP_DAYS = 90L
    private const val LEGACY_MUTE_PREFS = "safekeys_muted"

    private val io = Executors.newSingleThreadExecutor()
    private lateinit var dao: SafeKeysDao

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings

    private val muted: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private val _mutedCount = MutableStateFlow(0)
    val mutedCount: StateFlow<Int> = _mutedCount

    private val _trustedAdults = MutableStateFlow<List<TrustedAdult>>(emptyList())
    val trustedAdults: StateFlow<List<TrustedAdult>> = _trustedAdults

    @Volatile
    private var initialized = false

    /** Called from Application.onCreate. Loads once, off the main thread, and waits (a few ms). */
    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val app = context.applicationContext
        val db = Room.databaseBuilder(app, SafeKeysDatabase::class.java, DB_NAME)
            .addMigrations(SafeKeysDatabase.MIGRATION_1_2, SafeKeysDatabase.MIGRATION_2_3)
            .build()
        dao = db.dao()

        io.submit {
            val stored = dao.settings() ?: AppSettings()
            // Older versions had a free slider; keep the stored value equal to the level shown in settings.
            val current = stored.copy(threshold = SensitivityLevel.of(stored.threshold).threshold)
            dao.saveSettings(current)
            _settings.value = current
            _trustedAdults.value = dao.trustedAdults()
            migrateLegacyMutes(app)
            muted.addAll(dao.mutedIds())
            _mutedCount.value = muted.size
            dao.pruneStats(LocalDate.now().minusDays(STATS_KEEP_DAYS).toString())
        }.get()
        initialized = true
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        io.execute { dao.saveSettings(next) }
    }

    // ---------- muted conversations ----------

    fun isMuted(conversationId: String): Boolean = conversationId in muted

    fun mute(conversationId: String) {
        if (muted.add(conversationId)) {
            _mutedCount.value = muted.size
            io.execute { dao.mute(MutedConversation(conversationId, System.currentTimeMillis())) }
        }
    }

    fun clearMuted() {
        muted.clear()
        _mutedCount.value = 0
        io.execute { dao.clearMuted() }
    }

    // ---------- trusted adults ----------

    /** Returns false when the list is full. A number that is already saved only gets the new name. */
    fun saveTrustedAdult(adult: TrustedAdult): Boolean {
        val current = _trustedAdults.value
        val existing = current.firstOrNull { it.phone == adult.phone }
        if (existing == null && current.size >= TrustedAdult.MAX) return false
        val saved = if (existing != null) adult.copy(addedAt = existing.addedAt) else adult
        _trustedAdults.value =
            if (existing != null) current.map { if (it.phone == saved.phone) saved else it } else current + saved
        io.execute { dao.saveTrustedAdult(saved) }
        return true
    }

    fun removeTrustedAdult(phone: String) {
        _trustedAdults.value = _trustedAdults.value.filter { it.phone != phone }
        io.execute { dao.removeTrustedAdult(phone) }
    }

    // ---------- anonymous statistics ----------

    fun recordAlert(source: Int, severity: Severity) {
        if (severity == Severity.NONE) return
        val day = LocalDate.now().toString()
        io.execute { dao.recordStat(day, source, severity.rank) }
    }

    /** Blocking; call from a background thread / Dispatchers.IO. */
    fun statsForLastDays(days: Long): List<DailyStat> =
        dao.statsSince(LocalDate.now().minusDays(days - 1).toString())

    fun clearStats() {
        io.execute { dao.clearStats() }
    }

    /** Stage 2 stored mutes in SharedPreferences; move them into Room once. */
    private fun migrateLegacyMutes(context: Context) {
        val prefs = context.getSharedPreferences(LEGACY_MUTE_PREFS, Context.MODE_PRIVATE)
        val legacy = prefs.getStringSet("ids", null) ?: return
        val now = System.currentTimeMillis()
        legacy.forEach { dao.mute(MutedConversation(it, now)) }
        prefs.edit().clear().apply()
    }
}
