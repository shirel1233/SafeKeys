package app.safekeys.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomingAdvisorTest {

    private fun advice(severity: Severity, vararg cats: Category) =
        IncomingAdvisor.forDetection(Detection(severity, 0.9f, cats.toSet(), emptyList()))

    private fun kinds(a: IncomingAdvice) = a.replies.map { it.kind }

    @Test fun insult_offersPoliteFirmIgnore() =
        assertEquals(
            listOf(ReplyKind.POLITE, ReplyKind.FIRM, ReplyKind.IGNORE),
            kinds(advice(Severity.LOW, Category.INSULT)),
        )

    @Test fun threat_hasNoPoliteReply_andIgnoreFirst() {
        val a = advice(Severity.HIGH, Category.THREAT)
        assertFalse(ReplyKind.POLITE in kinds(a))
        assertEquals(ReplyKind.IGNORE, a.replies.first().kind)
    }

    @Test fun extortion_tipsSayDoNotSend() {
        val a = advice(Severity.HIGH, Category.EXTORTION)
        assertTrue(a.tips.any { it.contains("לא לשלוח") })
        assertTrue(a.tips.any { it.contains("105") })
    }

    @Test fun extortionWinsOverThreat() {
        val a = advice(Severity.HIGH, Category.THREAT, Category.EXTORTION)
        assertTrue(a.headline.contains("לסחוט"))
    }

    @Test fun selfHarm_offersSupportAndHelpline() {
        val a = advice(Severity.HIGH, Category.SELF_HARM)
        assertEquals(ReplyKind.SUPPORTIVE, a.replies.first().kind)
        assertTrue(a.tips.any { it.contains("1201") })
    }

    @Test fun everyAdviceAllowsIgnoring() {
        for (cat in Category.values()) {
            assertTrue("missing IGNORE for $cat", ReplyKind.IGNORE in kinds(advice(Severity.HIGH, cat)))
        }
    }

    @Test fun ignoreHasNoText_othersDo() {
        for (cat in Category.values()) {
            for (r in advice(Severity.MEDIUM, cat).replies) {
                if (r.kind == ReplyKind.IGNORE) assertEquals(null, r.text)
                else assertTrue(!r.text.isNullOrBlank())
            }
        }
    }
}
