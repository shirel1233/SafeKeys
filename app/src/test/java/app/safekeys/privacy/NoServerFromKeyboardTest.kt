package app.safekeys.privacy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Source guards: keyboard code must stay local, and logs must never carry message text. */
class NoServerFromKeyboardTest {
    private val root = File("src/main/java/app/safekeys")

    private fun kt(dir: String) = File(root, dir).walkTopDown().filter { it.extension == "kt" }.toList()

    @Test fun keyboardPackageNeverTouchesTheNetworkLayer() {
        val files = kt("keyboard")
        assertTrue(files.isNotEmpty())
        for (f in files) {
            val src = f.readText()
            for (bad in listOf("analyzeIncoming", "app.safekeys.network", "okhttp", "HttpURLConnection", "SafeKeysApi", "Redactor", "resetConversation")) {
                assertFalse("${f.name} uses $bad", src.contains(bad))
            }
        }
    }

    @Test fun onlyTheNetworkPackageAndClassifiersImportOkHttp() {
        val offenders = root.walkTopDown().filter { it.extension == "kt" }
            .filter { it.readText().contains("import okhttp3") }
            .map { it.relativeTo(root).path.replace('\\', '/') }
            .filter { !it.startsWith("network/") && it != "detection/ClassifierProvider.kt" }
            .toList()
        assertTrue("unexpected okhttp use: $offenders", offenders.isEmpty())
    }

    @Test fun onlyTheApiClientLogsAndItLogsNoTextOrBodies() {
        val logging = root.walkTopDown().filter { it.extension == "kt" }
            .filter { Regex("\\bLog\\.[a-z]\\(").containsMatchIn(it.readText()) }.toList()
        assertTrue(logging.all { it.name == "SafeKeysApiClient.kt" })
        val line = File(root, "network/SafeKeysApiClient.kt").readLines().filter { it.contains("Log.") }
        assertTrue(line.all { it.contains("status=") && !it.contains("body") && !it.contains("text") && !it.contains("json") })
    }

    @Test fun noSecretsInBuildConfigOrSource() {
        val gradle = File("build.gradle.kts").readText()
        assertFalse(gradle.contains("OPENAI", ignoreCase = true))
        assertFalse(gradle.contains("sk-"))
        for (f in kt("")) assertFalse(f.name, Regex("sk-[A-Za-z0-9]{20,}").containsMatchIn(f.readText()))
    }
}
