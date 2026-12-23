package app.safekeys.detection

import android.content.Context
import app.safekeys.data.AppState
import app.safekeys.network.ServerConfig
import app.safekeys.network.ServerGate
import app.safekeys.network.SafeKeysApiClient
import java.io.File
import java.io.IOException

/**
 * One classifier per process, shared by the keyboard and both incoming layers.
 *
 * Dictionary sources, merged:
 *  1. assets/dictionary_he_en.txt (built into the APK)
 *  2. an optional extra file you can update WITHOUT rebuilding:
 *     Android/data/app.safekeys/files/dictionary_extra.txt
 *     (copy it with: adb push dictionary_extra.txt /sdcard/Android/data/app.safekeys/files/)
 *     then press "reload dictionary" in the settings screen.
 */
object ClassifierProvider {
    private const val DICTIONARY_ASSET = "dictionary_he_en.txt"
    const val EXTRA_FILE_NAME = "dictionary_extra.txt"

    @Volatile
    private var instance: RuleClassifier? = null

    @Volatile
    private var hybridInstance: HybridClassifier? = null

    /** Local rules plus the optional server. Incoming layers use [HybridClassifier.analyzeIncoming]; the keyboard uses [HybridClassifier.analyzeOutgoing]. */
    fun get(context: Context): AbuseClassifier = hybrid(context)

    /** Incoming-message layers call [HybridClassifier.analyzeIncoming] on this. */
    fun hybrid(context: Context): HybridClassifier =
        hybridInstance ?: synchronized(this) {
            hybridInstance ?: createHybrid(context.applicationContext).also { hybridInstance = it }
        }

    /** Call after the server address or the consent changes, so the client is rebuilt with the new settings. */
    fun refreshServer() {
        synchronized(this) { hybridInstance = null }
    }

    private fun createHybrid(app: Context): HybridClassifier = HybridClassifier(
        localProvider = { classifier(app) },
        api = ServerConfig.baseUrl(app)?.let { SafeKeysApiClient(it) },
        gate = { conversationId, layer, appKey ->
            ServerGate.allowed(
                settings = AppState.settings.value,
                layer = layer,
                appKey = appKey,
                conversationId = conversationId,
                now = System.currentTimeMillis(),
                isMuted = { AppState.isMuted(it) },
            )
        },
    )

    /** Number of dictionary entries currently loaded (for the settings screen). */
    fun entryCount(context: Context): Int = classifier(context).entryCount

    fun extraFile(context: Context): File? =
        context.getExternalFilesDir(null)?.let { File(it, EXTRA_FILE_NAME) }

    /** Re-reads both dictionary files. Call from a background thread. */
    fun reload(context: Context): Int {
        val fresh = load(context.applicationContext)
        synchronized(this) { instance = fresh }
        return fresh.entryCount
    }

    private fun classifier(context: Context): RuleClassifier =
        instance ?: synchronized(this) {
            instance ?: load(context.applicationContext).also { instance = it }
        }

    private fun load(context: Context): RuleClassifier {
        val lines = ArrayList<String>()
        try {
            context.assets.open(DICTIONARY_ASSET).bufferedReader(Charsets.UTF_8).useLines { lines.addAll(it) }
        } catch (e: IOException) {
            // Missing asset: continue with patterns and the extra file only.
        }
        try {
            extraFile(context)?.takeIf { it.isFile }?.useLines(Charsets.UTF_8) { lines.addAll(it) }
        } catch (e: IOException) {
            // Unreadable extra file: ignore it.
        }
        return RuleClassifier.fromLines(lines)
    }
}
