package app.safekeys.detection

import app.safekeys.data.Layer
import app.safekeys.network.AnalyzeMessageRole
import app.safekeys.network.ApiResult
import app.safekeys.network.CircuitBreaker
import app.safekeys.network.FailureReason
import app.safekeys.network.RecentMessageGuard
import app.safekeys.network.SafeKeysApi
import app.safekeys.network.ServerSeverity
import app.safekeys.network.ServerVerdict
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class HybridClassifierTest {

    private data class AnalyzeCall(val conversationId: String, val text: String, val role: AnalyzeMessageRole)

    private class FakeApi(
        var result: () -> ApiResult<ServerVerdict> = { ApiResult.Ok(verdict(ServerSeverity.LOW, 0.1f)) },
        var delayMs: Long = 0,
    ) : SafeKeysApi {
        val analyzed = CopyOnWriteArrayList<AnalyzeCall>()
        val resets = CopyOnWriteArrayList<String>()
        override suspend fun analyze(
            conversationId: String,
            text: String,
            role: AnalyzeMessageRole,
        ): ApiResult<ServerVerdict> {
            analyzed += AnalyzeCall(conversationId, text, role)
            if (delayMs > 0) delay(delayMs)
            return result()
        }
        override suspend fun reset(conversationId: String): ApiResult<Int> { resets += conversationId; return ApiResult.Ok(1) }
    }

    companion object {
        fun verdict(s: ServerSeverity, score: Float, category: String? = null) =
            ServerVerdict(s, score, false, category, emptyList(), false, emptyList())
    }

    private val localNone = Detection.NONE
    private val localLow = Detection(Severity.LOW, 0.5f, setOf(Category.INSULT), listOf("t"))
    private val localHigh = Detection(Severity.HIGH, 0.95f, setOf(Category.THREAT), listOf("t"))

    private fun hybrid(
        api: SafeKeysApi?,
        local: Detection = localNone,
        gate: () -> Boolean = { true },
        breaker: CircuitBreaker = CircuitBreaker(),
        waitMs: Long = 2_000,
    ) = HybridClassifier(
        localProvider = { object : AbuseClassifier { override fun classify(text: String) = local } },
        api = api,
        gate = { _, _, _ -> gate() },
        guard = RecentMessageGuard(),
        breaker = breaker,
        decisionWaitMs = waitMs,
        scope = CoroutineScope(Dispatchers.Unconfined),
    )

    private fun incoming(text: String = "את מכוערת", conv: String = "c1") =
        HybridClassifier.Incoming(text, conv, Layer.NOTIFICATIONS, "whatsapp")

    private fun outgoing(text: String = "אתה דפוק", conv: String = "c1") =
        HybridClassifier.Outgoing(text, conv, "whatsapp")

    private suspend fun awaitCalls(api: FakeApi, n: Int) {
        val end = System.currentTimeMillis() + 3_000
        while (api.analyzed.size < n && System.currentTimeMillis() < end) delay(10)
    }

    // Nothing is sent when the gate (consent / incognito / mute) is closed

    @Test fun gateClosed_nothingSent_localResultUsed() = runBlocking {
        val api = FakeApi()
        val out = hybrid(api, local = localLow, gate = { false }).analyzeIncoming(incoming())
        assertEquals(HybridClassifier.Source.LOCAL_ONLY, out.source)
        assertSame(localLow, out.detection)
        assertTrue(api.analyzed.isEmpty())
    }

    @Test fun gateClosed_localHigh_stillNothingSent() = runBlocking {
        val api = FakeApi()
        val out = hybrid(api, local = localHigh, gate = { false }).analyzeIncoming(incoming())
        assertEquals(HybridClassifier.Source.LOCAL_HIGH, out.source)
        assertTrue(api.analyzed.isEmpty())
    }

    @Test fun noApiConfigured_localOnly() = runBlocking {
        val out = hybrid(null, local = localLow).analyzeIncoming(incoming())
        assertEquals(HybridClassifier.Source.LOCAL_ONLY, out.source)
    }

    // Keyboard text

    @Test fun keyboardClassifyNeverCallsTheServer() {
        val api = FakeApi()
        val h = hybrid(api, local = localLow)
        repeat(5) { assertSame(localLow, h.classify("טקסט מהמקלדת 0501234567")) }
        assertTrue(api.analyzed.isEmpty())
    }

    // Redaction before sending

    @Test fun onlyRedactedTextIsSent() = runBlocking {
        val api = FakeApi()
        hybrid(api).analyzeIncoming(incoming("תתקשרי 0501234567 או dana@mail.com"))
        assertEquals(1, api.analyzed.size)
        val sent = api.analyzed[0].text
        assertTrue(sent.contains("[PHONE]") && sent.contains("[EMAIL]"))
        assertFalse(sent.contains("0501234567") || sent.contains("dana"))
        assertEquals("c1", api.analyzed[0].conversationId)
    }

    @Test fun messagesWithNothingToAnalyseAreNotSent() = runBlocking {
        val api = FakeApi()
        val out = hybrid(api, local = localLow).analyzeIncoming(incoming("0501234567"))
        assertEquals(HybridClassifier.Source.LOCAL_ONLY, out.source)
        assertTrue(api.analyzed.isEmpty())
    }

    // Never downgrade a local HIGH

    @Test fun localHighIsNotDowngradedByServerLow() = runBlocking {
        val api = FakeApi(result = { ApiResult.Ok(verdict(ServerSeverity.LOW, 0.0f)) })
        val out = hybrid(api, local = localHigh).analyzeIncoming(incoming("אני אהרוג אותך"))
        assertEquals(HybridClassifier.Source.LOCAL_HIGH, out.source)
        assertSame(localHigh, out.detection)
        awaitCalls(api, 1) // still sent, in the background, for the server's conversation window
        assertEquals(1, api.analyzed.size)
    }

    @Test fun localHighReturnsEvenWhenServerIsSlow() = runBlocking {
        val api = FakeApi(delayMs = 5_000)
        val started = System.currentTimeMillis()
        val out = hybrid(api, local = localHigh).analyzeIncoming(incoming("אני אהרוג אותך"))
        // Unconfined scope runs the launch inline up to the first suspension, so only check the result.
        assertSame(localHigh, out.detection)
        assertTrue(System.currentTimeMillis() - started < 4_000)
    }

    // Server answer is merged

    @Test fun serverAnswerIsUsed() = runBlocking {
        val api = FakeApi(result = { ApiResult.Ok(verdict(ServerSeverity.MEDIUM, 0.7f, "bullying")) })
        val out = hybrid(api, local = localLow).analyzeIncoming(incoming())
        assertEquals(HybridClassifier.Source.SERVER, out.source)
        assertEquals(Severity.MEDIUM, out.detection.severity)
        assertTrue(out.detection.fromServer)
    }

    // Fallbacks

    @Test fun everyFailureTypeFallsBackToLocal() = runBlocking {
        for (reason in FailureReason.values()) {
            val api = FakeApi(result = { ApiResult.Failed(reason) })
            val out = hybrid(api, local = localLow).analyzeIncoming(incoming())
            assertEquals("$reason", HybridClassifier.Source.LOCAL_FALLBACK, out.source)
            assertSame("$reason", localLow, out.detection)
        }
    }

    @Test fun slowServerFallsBackAfterTheWait() = runBlocking {
        val api = FakeApi(delayMs = 5_000)
        val out = hybrid(api, local = localLow, waitMs = 100).analyzeIncoming(incoming())
        assertEquals(HybridClassifier.Source.LOCAL_FALLBACK, out.source)
        assertSame(localLow, out.detection)
    }

    @Test fun breakerOpensAfterRepeatedFailuresAndStopsCalling() = runBlocking {
        val api = FakeApi(result = { ApiResult.Failed(FailureReason.UNREACHABLE) })
        val h = hybrid(api, local = localLow, breaker = CircuitBreaker(failureThreshold = 3, openMs = 60_000))
        repeat(3) { i -> h.analyzeIncoming(incoming("הודעה מספר $i")) }
        assertEquals(3, api.analyzed.size)
        val out = h.analyzeIncoming(incoming("הודעה נוספת"))
        assertEquals(HybridClassifier.Source.LOCAL_FALLBACK, out.source)
        assertEquals(3, api.analyzed.size) // no 4th call while open
    }

    // Deduplicator

    @Test fun sameMessageFromTwoLayersIsSentOnce() = runBlocking {
        val api = FakeApi()
        val h = hybrid(api, local = localLow)
        val first = h.analyzeIncoming(incoming("את מכוערת"))
        val second = h.analyzeIncoming(incoming("את מכוערת"))
        assertFalse(first.skipped)
        assertTrue(second.skipped)
        assertEquals(1, api.analyzed.size)
    }

    // Reset

    @Test fun resetClearsOnlyThatConversation() = runBlocking {
        val api = FakeApi()
        val h = hybrid(api)
        h.analyzeIncoming(incoming("הודעה אחת", "a"))
        h.analyzeIncoming(incoming("הודעה שתיים", "b"))
        h.resetConversation("a")
        assertEquals(listOf("a"), api.resets.toList())
        h.resetAllKnown()
        assertEquals(listOf("a", "b"), api.resets.toList())
    }

    // Outgoing (keyboard)

    @Test fun outgoingGateClosed_nothingSent() = runBlocking {
        val api = FakeApi()
        val out = hybrid(api, local = localLow, gate = { false }).analyzeOutgoing(outgoing())
        assertEquals(HybridClassifier.Source.LOCAL_ONLY, out.source)
        assertTrue(api.analyzed.isEmpty())
    }

    @Test fun outgoingSendsUserRole() = runBlocking {
        val api = FakeApi(result = { ApiResult.Ok(verdict(ServerSeverity.MEDIUM, 0.55f, "bullying")) })
        hybrid(api, local = localLow).analyzeOutgoing(outgoing())
        assertEquals(1, api.analyzed.size)
        assertEquals(AnalyzeMessageRole.USER, api.analyzed[0].role)
    }

    @Test fun incomingSendsPeerRole() = runBlocking {
        val api = FakeApi()
        hybrid(api, local = localLow).analyzeIncoming(incoming())
        assertEquals(AnalyzeMessageRole.PEER, api.analyzed[0].role)
    }

    @Test fun outgoingLocalHigh_stillSentInBackground() = runBlocking {
        val api = FakeApi()
        val out = hybrid(api, local = localHigh).analyzeOutgoing(outgoing("אני אהרוג אותך"))
        assertEquals(HybridClassifier.Source.LOCAL_HIGH, out.source)
        awaitCalls(api, 1)
        assertEquals(AnalyzeMessageRole.USER, api.analyzed[0].role)
    }
}
