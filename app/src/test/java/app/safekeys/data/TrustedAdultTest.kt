package app.safekeys.data

import app.safekeys.detection.Severity
import app.safekeys.detection.Detection
import app.safekeys.detection.Escalation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrustedAdultTest {

    @Test fun phoneIsNormalized() {
        assertEquals("0501234567", TrustedAdult.normalizePhone(" 050-123 4567 "))
        assertEquals("+972501234567", TrustedAdult.normalizePhone("+972 (50) 123-4567"))
    }

    @Test fun invalidPhoneIsRejected() {
        assertNull(TrustedAdult.normalizePhone(""))
        assertNull(TrustedAdult.normalizePhone("אמא"))
        assertNull(TrustedAdult.normalizePhone("123"))
        assertNull(TrustedAdult.normalizePhone("1234567890123456"))
    }

    @Test fun nameIsRequired() {
        assertNull(TrustedAdult.of("  ", "0501234567", 1L))
        assertEquals(TrustedAdult("0501234567", "אמא", 1L), TrustedAdult.of(" אמא ", "050-1234567", 1L))
    }
}

class SensitivityLevelTest {

    private fun shown(level: SensitivityLevel, severity: Severity, confidence: Float): Boolean {
        val d = Detection(severity, confidence, emptySet(), emptyList())
        return d.isAlert(Escalation.effectiveThreshold(d, level.threshold))
    }

    @Test fun everyLevelMapsToItself() =
        SensitivityLevel.entries.forEach { assertEquals(it, SensitivityLevel.of(it.threshold)) }

    @Test fun oldSliderValuesMapToTheClosestLevel() {
        assertEquals(SensitivityLevel.MORE, SensitivityLevel.of(0.4f))
        assertEquals(SensitivityLevel.NORMAL, SensitivityLevel.of(0.5f))
        assertEquals(SensitivityLevel.LESS, SensitivityLevel.of(0.9f))
    }

    @Test fun lessHidesOnlyASingleMildInsult() {
        assertFalse(shown(SensitivityLevel.LESS, Severity.LOW, 0.5f))
        assertTrue(shown(SensitivityLevel.NORMAL, Severity.LOW, 0.5f))
        assertTrue(shown(SensitivityLevel.LESS, Severity.MEDIUM, 0.7f))
    }

    @Test fun dangerIsShownAtEveryLevel() =
        SensitivityLevel.entries.forEach { assertTrue(shown(it, Severity.HIGH, 0.5f)) }
}
