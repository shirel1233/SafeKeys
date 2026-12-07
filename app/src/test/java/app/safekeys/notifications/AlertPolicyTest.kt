package app.safekeys.notifications

import app.safekeys.detection.Category
import app.safekeys.detection.Detection
import app.safekeys.detection.Severity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertPolicyTest {

    private val muted = mutableSetOf<String>()
    private val policy = AlertPolicy(isMuted = { it in muted })

    private val low = Detection(Severity.LOW, 0.5f, setOf(Category.INSULT), listOf("x"))
    private val medium = Detection(Severity.MEDIUM, 0.7f, setOf(Category.HUMILIATION), listOf("x"))
    private val high = Detection(Severity.HIGH, 1f, setOf(Category.THREAT), listOf("x"))
    private val weak = Detection(Severity.HIGH, 0.4f, setOf(Category.THREAT), listOf("x"))

    private val sec = 1_000L
    private val min = 60 * sec

    @Test fun belowThreshold_noAlert() {
        assertFalse(policy.evaluate("c1", weak, 0).show)
        assertFalse(policy.evaluate("c1", Detection.NONE, 0).show)
    }

    @Test fun firstMessage_isLoud() {
        val d = policy.evaluate("c1", low, 0)
        assertTrue(d.show)
        assertTrue(d.loud)
        assertEquals(1, d.count)
    }

    @Test fun secondWithinCooldown_isMergedAndSilent() {
        policy.evaluate("c1", low, 0)
        val d = policy.evaluate("c1", low, 10 * sec)
        assertTrue(d.show)
        assertFalse(d.loud)
        assertEquals(2, d.count)
    }

    @Test fun afterCooldown_isLoudAgain() {
        policy.evaluate("c1", medium, 0)
        assertTrue(policy.evaluate("c1", medium, 2 * min).loud)
    }

    @Test fun repeatedInsults_escalateToMediumAndAlert() {
        policy.evaluate("c1", low, 0)
        policy.evaluate("c1", low, 5 * sec)
        val third = policy.evaluate("c1", low, 10 * sec)
        assertEquals(Severity.MEDIUM, third.severity)
        assertTrue("escalation should alert even inside the cooldown", third.loud)
    }

    @Test fun higherSeverity_alertsInsideCooldown() {
        policy.evaluate("c1", low, 0)
        val d = policy.evaluate("c1", high, 5 * sec)
        assertEquals(Severity.HIGH, d.severity)
        assertTrue(d.loud)
    }

    @Test fun shownSeverity_staysAtMaxInWindow() {
        policy.evaluate("c1", high, 0)
        assertEquals(Severity.HIGH, policy.evaluate("c1", low, 5 * sec).severity)
    }

    @Test fun oldEvents_leaveTheWindow() {
        policy.evaluate("c1", low, 0)
        policy.evaluate("c1", low, sec)
        val d = policy.evaluate("c1", low, 20 * min)
        assertEquals(1, d.count)
        assertEquals(Severity.LOW, d.severity)
    }

    @Test fun conversationsAreIndependent() {
        policy.evaluate("c1", low, 0)
        val other = policy.evaluate("c2", low, sec)
        assertTrue(other.loud)
        assertEquals(1, other.count)
    }

    @Test fun mutedConversation_isSkipped() {
        muted += "c1"
        assertFalse(policy.evaluate("c1", medium, 0).show)
    }

    @Test fun mutedConversation_stillShowsDanger() {
        muted += "c1"
        val d = policy.evaluate("c1", high, 0)
        assertTrue(d.show)
        assertTrue(d.loud)
    }

    @Test fun reset_forgetsHistory() {
        policy.evaluate("c1", low, 0)
        policy.evaluate("c1", low, sec)
        policy.reset("c1")
        assertEquals(1, policy.evaluate("c1", low, 2 * sec).count)
    }
}
