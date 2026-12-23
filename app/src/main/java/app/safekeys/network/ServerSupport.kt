package app.safekeys.network

import android.content.Context
import app.safekeys.BuildConfig
import app.safekeys.data.AppSettings
import app.safekeys.data.Layer
import app.safekeys.data.MonitoringRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest

/** Where the server is. Release builds accept HTTPS only; debug builds may also use plain HTTP to a local host. */
object ServerConfig {
    private const val PREFS = "safekeys_server"
    private const val KEY_DEBUG_URL = "debug_base_url"

    /** Base URL for this build, or null when the configured value is not allowed (then the app stays local). */
    fun baseUrl(context: Context?): String? {
        val raw = if (BuildConfig.DEBUG) {
            debugOverride(context) ?: BuildConfig.SERVER_BASE_URL
        } else {
            BuildConfig.SERVER_BASE_URL
        }
        return validateBaseUrl(raw, debugBuild = BuildConfig.DEBUG)
    }

    /** Debug builds only: the URL typed in Settings (long-press the server line). Never used in release. */
    fun debugOverride(context: Context?): String? {
        if (!BuildConfig.DEBUG || context == null) return null
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_DEBUG_URL, null)?.takeIf { it.isNotBlank() }
    }

    fun setDebugOverride(context: Context, url: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (url.isNullOrBlank()) remove(KEY_DEBUG_URL) else putString(KEY_DEBUG_URL, url.trim())
        }.apply()
    }

    /**
     * Pure rule, unit-tested. Returns the normalised URL (no trailing slash) or null.
     * Plain HTTP only for localhost and the emulator host, and only in debug builds.
     */
    fun validateBaseUrl(raw: String, debugBuild: Boolean): String? {
        val url = raw.trim().trimEnd('/').toHttpUrlOrNull() ?: return null
        val localHost = url.host == "localhost" || url.host == "127.0.0.1" || url.host == "10.0.2.2"
        return when (url.scheme) {
            "https" -> url.toString().trimEnd('/')
            "http" -> if (debugBuild && localHost) url.toString().trimEnd('/') else null
            else -> null
        }
    }
}

/** Opens the server path only when every rule allows it. Pure given its inputs. */
object ServerGate {
    /**
     * Sending needs: the server switch on, consent given, not in Incognito, the layer and app monitored,
     * and the conversation not muted (including keyboard outgoing when the keyboard layer is enabled).
     */
    fun allowed(
        settings: AppSettings,
        layer: Layer,
        appKey: String?,
        conversationId: String,
        now: Long,
        isMuted: (String) -> Boolean,
    ): Boolean =
        settings.serverAnalysisEnabled &&
            MonitoringRules.isActive(settings, layer, appKey, now) &&
            (layer != Layer.KEYBOARD || appKey != null) &&
            !isMuted(conversationId)
}

/** Honest status for the settings screen. Holds no message data. */
object ServerStatus {
    enum class State { CONNECTED, LOCAL_MODE }

    private val _state = MutableStateFlow(State.LOCAL_MODE)
    val state: StateFlow<State> = _state

    fun reportSuccess() { _state.value = State.CONNECTED }
    fun reportFailure() { _state.value = State.LOCAL_MODE }
}

/**
 * Stops calling the server for [openMs] after [failureThreshold] failures in a row, so a dead server
 * does not add latency or drain the battery. After the back-off one request is allowed again (probe).
 */
class CircuitBreaker(
    private val failureThreshold: Int = 3,
    private val openMs: Long = 30_000L,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var consecutiveFailures = 0
    private var openUntil = 0L

    @Synchronized
    fun allowRequest(): Boolean = clock() >= openUntil

    @Synchronized
    fun onSuccess() {
        consecutiveFailures = 0
        openUntil = 0L
    }

    @Synchronized
    fun onFailure() {
        consecutiveFailures++
        if (consecutiveFailures >= failureThreshold) {
            openUntil = clock() + openMs
        }
    }
}

/**
 * Short memory of messages already sent, keyed by a hash of (conversation id, redacted text).
 * The same message can arrive through the notification layer and the screen layer; it must count once.
 * Only hashes are kept, in memory, for [windowMs].
 */
class RecentMessageGuard(
    private val windowMs: Long = 60_000L,
    private val maxEntries: Int = 500,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val seen = LinkedHashMap<String, Long>()

    /** True the first time a message is seen inside the window, false for repeats. */
    @Synchronized
    fun firstSeen(conversationId: String, redactedText: String): Boolean {
        val now = clock()
        val key = hash("$conversationId\u0000$redactedText")
        val previous = seen[key]
        if (previous != null && now - previous <= windowMs) return false
        seen.remove(key)
        seen[key] = now
        while (seen.size > maxEntries) seen.remove(seen.keys.first())
        return true
    }

    private fun hash(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
