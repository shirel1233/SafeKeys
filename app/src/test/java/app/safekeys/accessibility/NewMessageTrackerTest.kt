package app.safekeys.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewMessageTrackerTest {

    private val h = 2000
    private val tracker = NewMessageTracker(graceMs = 1_500)

    private fun msg(text: String, top: Int, index: Int = 0) =
        VisibleMessage(text, top, top + 80, (text + "#" + index).hashCode())

    private val old1 = msg("ישן 1", 400)
    private val old2 = msg("ישן 2", 1500)

    @Test fun openingAChat_absorbsWhatIsAlreadyThere() {
        assertTrue(tracker.process("c1", listOf(old1, old2), h, now = 0).isEmpty())
        // Even after the grace period, those messages are already known.
        assertTrue(tracker.process("c1", listOf(old1, old2), h, now = 5_000).isEmpty())
    }

    @Test fun lazyLoadingDuringGrace_isAbsorbed() {
        tracker.process("c1", listOf(old1), h, now = 0)
        assertTrue(tracker.process("c1", listOf(old1, old2), h, now = 800).isEmpty())
        assertTrue(tracker.process("c1", listOf(old1, old2), h, now = 3_000).isEmpty())
    }

    @Test fun newMessageAtBottom_isReported() {
        tracker.process("c1", listOf(old1, old2), h, now = 0)
        val incoming = msg("חדש", 1700)
        assertEquals(listOf(incoming), tracker.process("c1", listOf(old1, old2, incoming), h, now = 4_000))
    }

    @Test fun sameNewMessageIsReportedOnce() {
        tracker.process("c1", listOf(old1), h, now = 0)
        val incoming = msg("חדש", 1700)
        tracker.process("c1", listOf(old1, incoming), h, now = 4_000)
        assertTrue(tracker.process("c1", listOf(old1, incoming), h, now = 4_500).isEmpty())
    }

    @Test fun olderMessageRevealedByScrollingUp_isNotReported() {
        tracker.process("c1", listOf(old2), h, now = 0)
        val scrolledIn = msg("ישן מאוד", 200)
        assertTrue(tracker.process("c1", listOf(scrolledIn, old2), h, now = 4_000).isEmpty())
    }

    @Test fun switchingConversation_startsANewGrace() {
        tracker.process("c1", listOf(old1), h, now = 0)
        assertTrue(tracker.process("c2", listOf(msg("בשיחה אחרת", 1700)), h, now = 10_000).isEmpty())
    }

    @Test fun windowChange_startsANewGrace() {
        tracker.process("c1", listOf(old1), h, now = 0)
        tracker.onWindowChanged(now = 10_000)
        // Arrived while the user was away; the notification layer already handled it.
        assertTrue(tracker.process("c1", listOf(old1, msg("בזמן שלא היית", 1700)), h, now = 10_500).isEmpty())
        val live = msg("בזמן אמת", 1750)
        assertEquals(listOf(live), tracker.process("c1", listOf(old1, live), h, now = 13_000))
    }

    @Test fun conversationsDoNotShareMemory() {
        val text = msg("אותו טקסט", 1700)
        tracker.process("c1", listOf(text), h, now = 0)
        tracker.process("c2", emptyList(), h, now = 10_000)
        assertEquals(listOf(text), tracker.process("c2", listOf(text), h, now = 20_000))
    }
}
