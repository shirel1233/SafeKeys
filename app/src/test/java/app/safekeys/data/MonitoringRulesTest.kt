package app.safekeys.data

import app.safekeys.detection.Category
import app.safekeys.detection.Detection
import app.safekeys.detection.Escalation
import app.safekeys.detection.Severity
import app.safekeys.notifications.AlertPolicy
import app.safekeys.notifications.MonitoredApps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitoringRulesTest {

    private val now = 1_000_000L
    private val consented = AppSettings(consentVersion = MonitoringRules.CONSENT_VERSION)

    @Test fun nothingRunsBeforeConsent() {
        val s = AppSettings()
        for (layer in Layer.values()) assertFalse(MonitoringRules.isActive(s, layer, null, now))
    }

    @Test fun afterConsent_allLayersRunByDefault() {
        assertTrue(MonitoringRules.isActive(consented, Layer.KEYBOARD, null, now))
        assertTrue(MonitoringRules.isActive(consented, Layer.NOTIFICATIONS, MonitoredAppKeys.WHATSAPP, now))
        assertTrue(MonitoringRules.isActive(consented, Layer.SCREEN, MonitoredAppKeys.SMS, now))
    }

    @Test fun incognitoPausesEverything() {
        val s = consented.copy(incognitoUntil = now + 60_000)
        for (layer in Layer.values()) assertFalse(MonitoringRules.isActive(s, layer, MonitoredAppKeys.WHATSAPP, now))
    }

    @Test fun incognitoEndsByItself() {
        val s = consented.copy(incognitoUntil = now + 60_000)
        assertTrue(MonitoringRules.isActive(s, Layer.KEYBOARD, null, now + 60_000))
    }

    @Test fun incognitoUntilTurnedOff() {
        val until = MonitoringRules.incognitoEnd(now, null)
        assertEquals(Long.MAX_VALUE, until)
        assertTrue(MonitoringRules.isIncognito(consented.copy(incognitoUntil = until), now + 365L * 24 * 3600 * 1000))
        assertEquals(now + 1_800_000, MonitoringRules.incognitoEnd(now, 1_800_000))
    }

    @Test fun layerSwitches() {
        assertFalse(MonitoringRules.isActive(consented.copy(keyboardEnabled = false), Layer.KEYBOARD, null, now))
        assertFalse(MonitoringRules.isActive(consented.copy(notificationLayerEnabled = false), Layer.NOTIFICATIONS, "whatsapp", now))
        assertFalse(MonitoringRules.isActive(consented.copy(screenLayerEnabled = false), Layer.SCREEN, "whatsapp", now))
        // Turning one layer off does not affect the others.
        assertTrue(MonitoringRules.isActive(consented.copy(keyboardEnabled = false), Layer.SCREEN, "whatsapp", now))
    }

    @Test fun onlySelectedAppsAreRead() {
        val s = consented.copy(monitoredApps = "whatsapp, sms,")
        assertEquals(setOf("whatsapp", "sms"), s.monitoredAppSet)
        assertTrue(MonitoringRules.isActive(s, Layer.SCREEN, MonitoredAppKeys.WHATSAPP, now))
        assertFalse(MonitoringRules.isActive(s, Layer.SCREEN, MonitoredAppKeys.TELEGRAM, now))
        assertFalse(MonitoringRules.isActive(s.copy(monitoredApps = ""), Layer.NOTIFICATIONS, "whatsapp", now))
    }
}

class SettingsEffectsTest {

    private fun d(sev: Severity, conf: Float) = Detection(sev, conf, setOf(Category.INSULT), emptyList())

    @Test fun userThresholdNeverHidesDanger() {
        assertEquals(0.5f, Escalation.effectiveThreshold(d(Severity.HIGH, 0.9f), 0.9f), 0.0001f)
        assertEquals(0.3f, Escalation.effectiveThreshold(d(Severity.HIGH, 0.9f), 0.3f), 0.0001f)
        assertEquals(0.9f, Escalation.effectiveThreshold(d(Severity.LOW, 0.9f), 0.9f), 0.0001f)
    }

    @Test fun policyUsesCurrentThreshold() {
        var threshold = 0.5f
        val policy = AlertPolicy(isMuted = { false }, threshold = { threshold })
        assertTrue(policy.evaluate("c1", d(Severity.LOW, 0.5f), 0).show)
        threshold = 0.8f
        assertFalse(policy.evaluate("c2", d(Severity.LOW, 0.5f), 0).show)
        assertTrue(policy.evaluate("c3", d(Severity.HIGH, 0.6f), 0).show)
    }
}

class AppKeysTest {

    @Test fun packagesMapToKeys() {
        assertEquals(MonitoredAppKeys.WHATSAPP, MonitoredApps.appKey("com.whatsapp", null))
        assertEquals(MonitoredAppKeys.WHATSAPP_BUSINESS, MonitoredApps.appKey("com.whatsapp.w4b", null))
        assertEquals(MonitoredAppKeys.TELEGRAM, MonitoredApps.appKey("org.telegram.messenger.web", null))
        assertEquals(MonitoredAppKeys.SMS, MonitoredApps.appKey("com.example.sms", "com.example.sms"))
        assertEquals(null, MonitoredApps.appKey("com.bank.app", "com.example.sms"))
    }

    @Test fun packagesForSelection() {
        assertEquals(
            setOf("org.telegram.messenger", "org.telegram.messenger.web"),
            MonitoredApps.packagesFor(setOf(MonitoredAppKeys.TELEGRAM), null),
        )
        val sms = MonitoredApps.packagesFor(setOf(MonitoredAppKeys.SMS), "com.example.sms")
        assertTrue("com.example.sms" in sms && "com.google.android.apps.messaging" in sms)
        assertTrue(MonitoredApps.packagesFor(emptySet(), "com.example.sms").isEmpty())
    }
}
