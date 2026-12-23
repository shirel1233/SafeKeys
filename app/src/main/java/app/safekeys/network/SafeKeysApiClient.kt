package app.safekeys.network

import android.util.Log
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlinx.coroutines.delay

/**
 * OkHttp implementation of [SafeKeysApi].
 *
 * Rules:
 *  - connect timeout about 2 s, read timeout about 8 s (background monitoring and outgoing drafts)
 *  - a single retry, and only for "connection refused / unknown host", which fail before the request is sent
 *  - never retried after a read timeout: the server may already have counted the message
 *  - logs only status codes and durations, never bodies or message text
 */
class SafeKeysApiClient(
    private val baseUrl: String,
    private val http: OkHttpClient = defaultClient(),
    private val retryDelayMs: Long = 250L,
    /** Reserved for a future per-install token header. Empty for now (no auth yet). */
    private val extraHeaders: () -> Map<String, String> = { emptyMap() },
) : SafeKeysApi {

    private val gson = GsonBuilder().disableHtmlEscaping().create()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    override suspend fun analyze(
        conversationId: String,
        text: String,
        role: AnalyzeMessageRole = AnalyzeMessageRole.PEER,
    ): ApiResult<ServerVerdict> {
        val body = gson.toJson(
            AnalyzeRequestDto(
                conversationId,
                text,
                role = role.wire.takeIf { role != AnalyzeMessageRole.PEER },
            ),
        )
        return when (val raw = postWithOneRetry("/analyze", body)) {
            is ApiResult.Failed -> raw
            is ApiResult.Ok -> VerdictParser.parseAnalyze(raw.value)?.let { ApiResult.Ok(it) }
                ?: ApiResult.Failed(FailureReason.MALFORMED)
        }
    }

    override suspend fun reset(conversationId: String): ApiResult<Int> {
        val body = gson.toJson(mapOf("conversation_id" to conversationId))
        return when (val raw = postWithOneRetry("/reset", body)) {
            is ApiResult.Failed -> raw
            is ApiResult.Ok -> VerdictParser.parseReset(raw.value)?.let { ApiResult.Ok(it) }
                ?: ApiResult.Failed(FailureReason.MALFORMED)
        }
    }

    private suspend fun postWithOneRetry(path: String, json: String): ApiResult<String> {
        val first = execute(path, json)
        if (first is ApiResult.Failed && first.reason == FailureReason.UNREACHABLE) {
            delay(retryDelayMs)
            return execute(path, json)
        }
        return first
    }

    private suspend fun execute(path: String, json: String): ApiResult<String> = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(baseUrl + path)
            .post(json.toRequestBody(jsonType))
            .header("Accept", "application/json")
        extraHeaders().forEach { (name, value) -> builder.header(name, value) }
        val call = http.newCall(builder.build())
        // If the coroutine is cancelled (the user typed on, the service stopped), drop the request too.
        currentCoroutineContext()[Job]?.invokeOnCompletion { cause -> if (cause != null) call.cancel() }

        val started = System.nanoTime()
        try {
            call.execute().use { response ->
                val code = response.code
                val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
                Log.d(TAG, "$path status=$code ms=$elapsedMs")
                when {
                    code == 429 -> ApiResult.Failed(FailureReason.RATE_LIMITED, code)
                    code in 400..499 -> ApiResult.Failed(FailureReason.CLIENT_ERROR, code)
                    code >= 500 -> ApiResult.Failed(FailureReason.SERVER_ERROR, code)
                    !response.isSuccessful -> ApiResult.Failed(FailureReason.OTHER, code)
                    else -> {
                        // readNBytes is API 33+, so read through OkHttp's buffer (minSdk is 26).
                        val source = response.body?.source()
                        val bytes = if (source == null) {
                            ByteArray(0)
                        } else {
                            source.request(MAX_BODY_BYTES + 1)
                            source.buffer.readByteArray(minOf(source.buffer.size, MAX_BODY_BYTES + 1))
                        }
                        if (bytes.size > MAX_BODY_BYTES) {
                            ApiResult.Failed(FailureReason.MALFORMED, code)
                        } else {
                            ApiResult.Ok(String(bytes, Charsets.UTF_8))
                        }
                    }
                }
            }
        } catch (e: SocketTimeoutException) {
            // OkHttp reports a connect timeout as "failed to connect to ...". Everything else is a read timeout.
            if (e.message.orEmpty().startsWith("failed to connect")) {
                ApiResult.Failed(FailureReason.CONNECT_TIMEOUT)
            } else {
                ApiResult.Failed(FailureReason.READ_TIMEOUT)
            }
        } catch (e: ConnectException) {
            ApiResult.Failed(FailureReason.UNREACHABLE)
        } catch (e: UnknownHostException) {
            ApiResult.Failed(FailureReason.UNREACHABLE)
        } catch (e: SSLException) {
            ApiResult.Failed(FailureReason.TLS)
        } catch (e: InterruptedIOException) {
            ApiResult.Failed(FailureReason.READ_TIMEOUT)
        } catch (e: IOException) {
            ApiResult.Failed(FailureReason.OTHER)
        }
    }

    companion object {
        private const val TAG = "SafeKeysNet"
        const val CONNECT_TIMEOUT_MS = 2_000L
        const val READ_TIMEOUT_MS = 8_000L
        const val CALL_TIMEOUT_MS = 10_000L
        private const val MAX_BODY_BYTES = 64 * 1024L

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .callTimeout(CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            // OkHttp's own silent retries could resend a request the server already counted.
            .retryOnConnectionFailure(false)
            .build()
    }
}
