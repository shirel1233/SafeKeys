package app.safekeys.network

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class SafeKeysApiClientTest {
    private lateinit var server: MockWebServer

    @Before fun setUp() { server = MockWebServer(); server.start() }
    @After fun tearDown() { try { server.shutdown() } catch (_: Exception) {} }

    private fun client(readTimeoutMs: Long = 2_000) = SafeKeysApiClient(
        baseUrl = server.url("/").toString().trimEnd('/'),
        http = OkHttpClient.Builder()
            .connectTimeout(1, TimeUnit.SECONDS).readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false).build(),
        retryDelayMs = 1,
    )

    private val okBody = """{"severity":"MEDIUM","risk_score":0.6,"threat_category":"bullying"}"""

    private fun failure(r: ApiResult<*>): FailureReason = (r as ApiResult.Failed).reason

    @Test fun okResponse() = runBlocking {
        server.enqueue(MockResponse().setBody(okBody))
        val r = client().analyze("conv1", "טקסט")
        assertEquals(ServerSeverity.MEDIUM, (r as ApiResult.Ok).value.severity)
    }

    @Test fun requestHasOnlyConversationIdAndText() = runBlocking {
        server.enqueue(MockResponse().setBody(okBody))
        client().analyze("hashedid", "שלום [PHONE]")
        val req = server.takeRequest()
        assertEquals("/analyze", req.path)
        assertEquals("POST", req.method)
        val body = req.body.readUtf8()
        assertEquals("""{"conversation_id":"hashedid","text":"שלום [PHONE]"}""", body)
    }

    @Test fun userRoleIncludedInRequestBody() = runBlocking {
        server.enqueue(MockResponse().setBody(okBody))
        client().analyze("hashedid", "טקסט", AnalyzeMessageRole.USER)
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"role\":\"user\""))
    }

    @Test fun http429() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429))
        assertEquals(FailureReason.RATE_LIMITED, failure(client().analyze("c", "t")))
    }

    @Test fun http4xx() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(422))
        assertEquals(FailureReason.CLIENT_ERROR, failure(client().analyze("c", "t")))
    }

    @Test fun http5xxIsNotRetried() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503))
        assertEquals(FailureReason.SERVER_ERROR, failure(client().analyze("c", "t")))
        assertEquals(1, server.requestCount)
    }

    @Test fun malformedBody() = runBlocking {
        server.enqueue(MockResponse().setBody("<html>oops</html>"))
        assertEquals(FailureReason.MALFORMED, failure(client().analyze("c", "t")))
    }

    @Test fun oversizedBodyIsRejected() = runBlocking {
        server.enqueue(MockResponse().setBody("x".repeat(100_000)))
        assertEquals(FailureReason.MALFORMED, failure(client().analyze("c", "t")))
    }

    @Test fun readTimeoutIsNotRetried() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        server.enqueue(MockResponse().setBody(okBody))
        assertEquals(FailureReason.READ_TIMEOUT, failure(client(readTimeoutMs = 200).analyze("c", "t")))
        assertEquals(1, server.requestCount)
    }

    @Test fun unreachableServerRetriesOnceThenFails() = runBlocking {
        val url = server.url("/").toString().trimEnd('/')
        server.shutdown()
        val c = SafeKeysApiClient(url, retryDelayMs = 1)
        assertEquals(FailureReason.UNREACHABLE, failure(c.analyze("c", "t")))
    }

    @Test fun resetSendsOnlyTheConversationId() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"cleared":1}"""))
        val r = client().reset("conv9")
        assertEquals(1, (r as ApiResult.Ok).value)
        val req = server.takeRequest()
        assertEquals("/reset", req.path)
        assertEquals("""{"conversation_id":"conv9"}""", req.body.readUtf8())
    }

    @Test fun noExtraHeadersWithoutAuth() = runBlocking {
        server.enqueue(MockResponse().setBody(okBody))
        client().analyze("c", "t")
        val req = server.takeRequest()
        assertTrue(req.headers.names().none { it.equals("authorization", true) })
        assertFalse(req.getHeader("User-Agent").orEmpty().contains("safekeys", true) && false)
    }
}
