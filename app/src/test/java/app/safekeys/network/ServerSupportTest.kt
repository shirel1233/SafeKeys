package app.safekeys.network

import app.safekeys.data.AppSettings
import app.safekeys.data.Layer
import app.safekeys.data.MonitoredAppKeys
import app.safekeys.data.MonitoringRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerSupportTest {

    // Circuit breaker

    @Test fun breakerOpensAfterThreeFailuresAndProbesAfterBackoff() {
        var now = 1_000L
        val b = CircuitBreaker(failureThreshold = 3, openMs = 30_000L, clock = { now })
        assertTrue(b.allowRequest())
        b.onFailure(); b.onFailure()
        assertTrue(b.allowRequest())
        b.onFailure()
        assertFalse(b.allowRequest())
        now += 29_999
        assertFalse(b.allowRequest())
        now += 1
        assertTrue(b.allowRequest())
    }

    @Test fun breakerSuccessResetsTheCount() {
        val b = CircuitBreaker(failureThreshold = 3, openMs = 30_000L, clock = { 0L })
        b.onFailure(); b.onFailure(); b.onSuccess(); b.onFailure(); b.onFailure()
        assertTrue(b.allowRequest())
    }

    @Test fun breakerFailedProbeReopens() {
        var now = 0L
        val b = CircuitBreaker(failureThreshold = 2, openMs = 1_000L, clock = { now })
        b.onFailure(); b.onFailure()
        now = 1_000
        assertTrue(b.allowRequest())
        b.onFailure()
        assertFalse(b.allowRequest())
    }

    // Deduplicator

    @Test fun guardCountsTheSameMessageOnceInsideTheWindow() {
        var now = 0L
        val g = RecentMessageGuard(windowMs = 60_000L, clock = { now })
        assertTrue(g.firstSeen("c1", "hello"))
        now = 59_000
        assertFalse(g.firstSeen("c1", "hello"))
    }

    @Test fun guardAllowsAgainAfterTheWindow() {
        var now = 0L
        val g = RecentMessageGuard(windowMs = 60_000L, clock = { now })
        assertTrue(g.firstSeen("c1", "hello"))
        now = 60_001
        assertTrue(g.firstSeen("c1", "hello"))
    }

    @Test fun guardSeparatesConversationsAndTexts() {
        val g = RecentMessageGuard(clock = { 0L })
        assertTrue(g.firstSeen("c1", "hello"))
        assertTrue(g.firstSeen("c2", "hello"))
        assertTrue(g.firstSeen("c1", "other"))
    }

    @Test fun guardIsBounded() {
        val g = RecentMessageGuard(maxEntries = 3, clock = { 0L })
        for (i in 1..5) g.firstSeen("c", "m$i")
        assertTrue(g.firstSeen("c", "m1")) // evicted, so seen as new
    }

    // URL rules

    @Test fun releaseAcceptsHttpsOnly() {
        assertEquals("https://api.example.com", ServerConfig.validateBaseUrl("https://api.example.com/", debugBuild = false))
        assertNull(ServerConfig.validateBaseUrl("http://localhost:8000", debugBuild = false))
        assertNull(ServerConfig.validateBaseUrl("http://api.example.com", debugBuild = false))
    }

    @Test fun debugAllowsCleartextOnlyForLocalHosts() {
        assertEquals("http://localhost:8000", ServerConfig.validateBaseUrl("http://localhost:8000", debugBuild = true))
        assertEquals("http://10.0.2.2:8000", ServerConfig.validateBaseUrl("http://10.0.2.2:8000", debugBuild = true))
        assertNull(ServerConfig.validateBaseUrl("http://api.example.com", debugBuild = true))
        assertNull(ServerConfig.validateBaseUrl("ftp://localhost", debugBuild = true))
        assertNull(ServerConfig.validateBaseUrl("garbage", debugBuild = true))
    }

    // Gate: consent, incognito, mute

    private val now = 1_000_000L
    private val on = AppSettings(consentVersion = MonitoringRules.CONSENT_VERSION, serverAnalysisEnabled = true)

    private fun allowed(s: AppSettings, muted: Boolean = false, layer: Layer = Layer.NOTIFICATIONS, app: String? = MonitoredAppKeys.WHATSAPP) =
        ServerGate.allowed(s, layer, app, "conv", now) { muted }

    @Test fun gateOpenWhenEverythingIsOn() = assertTrue(allowed(on))

    @Test fun gateClosedWhenServerSwitchOff() = assertFalse(allowed(on.copy(serverAnalysisEnabled = false)))

    @Test fun gateClosedWithoutAppConsent() = assertFalse(allowed(on.copy(consentVersion = 0)))

    @Test fun gateClosedInIncognito() = assertFalse(allowed(on.copy(incognitoUntil = now + 1)))

    @Test fun gateOpenAgainWhenIncognitoEnds() = assertTrue(allowed(on.copy(incognitoUntil = now)))

    @Test fun gateClosedForMutedConversation() = assertFalse(allowed(on, muted = true))

    @Test fun gateClosedForUnmonitoredAppOrLayer() {
        assertFalse(allowed(on.copy(monitoredApps = MonitoredAppKeys.SMS)))
        assertFalse(allowed(on.copy(notificationLayerEnabled = false)))
    }

    @Test fun gateOpenForKeyboardLayerWhenEnabled() =
        assertTrue(allowed(on, layer = Layer.KEYBOARD, app = MonitoredAppKeys.WHATSAPP))

    @Test fun gateClosedWhenKeyboardLayerDisabled() =
        assertFalse(allowed(on.copy(keyboardEnabled = false), layer = Layer.KEYBOARD, app = MonitoredAppKeys.WHATSAPP))

    @Test fun gateClosedForKeyboardWhenHostAppIsNotMonitored() =
        assertFalse(allowed(on, layer = Layer.KEYBOARD, app = null))
}
