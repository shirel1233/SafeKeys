package app.safekeys.detection

import app.safekeys.data.Layer
import app.safekeys.network.AnalyzeMessageRole
import app.safekeys.network.ApiResult
import app.safekeys.network.CircuitBreaker
import app.safekeys.network.RecentMessageGuard
import app.safekeys.network.Redactor
import app.safekeys.network.SafeKeysApi
import app.safekeys.network.ServerStatus
import app.safekeys.network.ServerVerdict
import app.safekeys.network.TextLimits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Local rules first, the server second.
 *
 *  - The local classifier always runs (it is free and works offline).
 *  - A local HIGH is returned at once. The server is still told about the message (in the background,
 *    answer ignored) so its conversation window stays complete. Self-harm and threats never wait on the network.
 *  - Otherwise the server is asked and its answer is merged with [ServerMerge]. If it is slow or unreachable,
 *    the local result stands. The user never sees an error.
 *  - [analyzeIncoming] handles peer messages; [analyzeOutgoing] handles keyboard drafts.
 *
 * Only redacted text leaves the device, and only when [gate] allows it.
 */
class HybridClassifier(
    private val localProvider: () -> AbuseClassifier,
    private val api: SafeKeysApi?,
    /** Consent, incognito, muted, monitored app and layer checks. */
    private val gate: (conversationId: String, layer: Layer, appKey: String?) -> Boolean,
    private val guard: RecentMessageGuard = RecentMessageGuard(),
    private val breaker: CircuitBreaker = CircuitBreaker(),
    /** How long incoming layers wait for the server before the local result is used. */
    private val decisionWaitMs: Long = INCOMING_DECISION_WAIT_MS,
    /** Shorter wait for outgoing drafts so typing stays responsive. */
    private val outgoingDecisionWaitMs: Long = OUTGOING_DECISION_WAIT_MS,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : AbuseClassifier {

    /** Conversation ids this app has sent to the server in this process (ids only, never text). */
    private val knownConversationIds: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Local only fallback when callers need a synchronous classifier. */
    override fun classify(text: String): Detection = localProvider().classify(text)

    /** One incoming message from the notification or screen layer. */
    data class Incoming(
        val text: String,
        val conversationId: String,
        val layer: Layer,
        val appKey: String?,
    )

    /** One outgoing draft from the keyboard. */
    data class Outgoing(
        val text: String,
        val conversationId: String,
        val appKey: String?,
    )

    enum class Source { LOCAL_HIGH, SERVER, LOCAL_FALLBACK, LOCAL_ONLY, DUPLICATE }

    /** [skipped] means this copy of the message was already handled elsewhere: do not count it again. */
    data class Outcome(val detection: Detection, val source: Source) {
        val skipped: Boolean get() = source == Source.DUPLICATE
    }

    /**
     * Returns as soon as the decision is final: immediately for a local HIGH, otherwise after the server
     * answers or after [decisionWaitMs] (then the local result stands). Never throws for network problems.
     */
    suspend fun analyzeIncoming(input: Incoming): Outcome {
        val local = withContext(Dispatchers.Default) { localProvider().classify(input.text) }

        if (local.severity == Severity.HIGH) {
            val client = api
            if (client != null && gate(input.conversationId, input.layer, input.appKey)) {
                scope.launch {
                    sendForMemoryOnly(client, input.conversationId, input.text, input.layer, input.appKey, AnalyzeMessageRole.PEER)
                }
            }
            return Outcome(local, Source.LOCAL_HIGH)
        }

        val client = api ?: return Outcome(local, Source.LOCAL_ONLY)
        if (!gate(input.conversationId, input.layer, input.appKey)) return Outcome(local, Source.LOCAL_ONLY)

        val prepared = prepareForServer(input.text) ?: return Outcome(local, Source.LOCAL_ONLY)
        if (!guard.firstSeen(input.conversationId, prepared)) return Outcome(local, Source.DUPLICATE)
        if (!breaker.allowRequest()) return Outcome(local, Source.LOCAL_FALLBACK)

        val verdict = withTimeoutOrNull(decisionWaitMs) {
            ask(client, input.conversationId, prepared, AnalyzeMessageRole.PEER)
        } ?: return Outcome(local, Source.LOCAL_FALLBACK)
        return Outcome(ServerMerge.merge(local, verdict), Source.SERVER)
    }

    suspend fun analyzeOutgoing(input: Outgoing): Outcome {
        val local = withContext(Dispatchers.Default) { localProvider().classify(input.text) }

        if (local.severity == Severity.HIGH) {
            val client = api
            if (client != null && gate(input.conversationId, Layer.KEYBOARD, input.appKey)) {
                scope.launch {
                    sendForMemoryOnly(
                        client,
                        input.conversationId,
                        input.text,
                        Layer.KEYBOARD,
                        input.appKey,
                        AnalyzeMessageRole.USER,
                    )
                }
            }
            return Outcome(local, Source.LOCAL_HIGH)
        }

        val client = api ?: return Outcome(local, Source.LOCAL_ONLY)
        if (!gate(input.conversationId, Layer.KEYBOARD, input.appKey)) return Outcome(local, Source.LOCAL_ONLY)

        val prepared = prepareForServer(input.text) ?: return Outcome(local, Source.LOCAL_ONLY)
        if (!guard.firstSeen(input.conversationId, prepared)) return Outcome(local, Source.DUPLICATE)
        if (!breaker.allowRequest()) return Outcome(local, Source.LOCAL_FALLBACK)

        val verdict = withTimeoutOrNull(outgoingDecisionWaitMs) {
            ask(client, input.conversationId, prepared, AnalyzeMessageRole.USER)
        } ?: return Outcome(local, Source.LOCAL_FALLBACK)
        return Outcome(ServerMerge.merge(local, verdict), Source.SERVER)
    }

    /** Best-effort: clears one conversation on the server. Never blocks, never resets other conversations. */
    fun resetConversation(conversationId: String) {
        knownConversationIds.remove(conversationId)
        val client = api ?: return
        scope.launch { client.reset(conversationId) }
    }

    /** Clears every conversation this process has sent. One call per id, never reset-all. */
    fun resetAllKnown() {
        knownConversationIds.toList().forEach { resetConversation(it) }
    }

    private suspend fun sendForMemoryOnly(
        client: SafeKeysApi,
        conversationId: String,
        text: String,
        layer: Layer,
        appKey: String?,
        role: AnalyzeMessageRole,
    ) {
        if (!gate(conversationId, layer, appKey)) return
        val prepared = prepareForServer(text) ?: return
        if (!guard.firstSeen(conversationId, prepared)) return
        if (!breaker.allowRequest()) return
        ask(client, conversationId, prepared, role)
    }

    private suspend fun prepareForServer(text: String): String? = withContext(Dispatchers.Default) {
        val redacted = Redactor.redactOrNull(text) ?: return@withContext null
        TextLimits.prepare(redacted)
    }

    private suspend fun ask(
        client: SafeKeysApi,
        conversationId: String,
        redactedText: String,
        role: AnalyzeMessageRole,
    ): ServerVerdict? {
        knownConversationIds.add(conversationId)
        return when (val result = client.analyze(conversationId, redactedText, role)) {
            is ApiResult.Ok -> {
                breaker.onSuccess()
                ServerStatus.reportSuccess()
                result.value
            }
            is ApiResult.Failed -> {
                breaker.onFailure()
                ServerStatus.reportFailure()
                null
            }
        }
    }

    companion object {
        const val INCOMING_DECISION_WAIT_MS = 8_000L
        const val OUTGOING_DECISION_WAIT_MS = 2_500L

        const val DECISION_WAIT_MS = INCOMING_DECISION_WAIT_MS
    }
}