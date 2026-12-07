package app.safekeys.notifications

import app.safekeys.detection.Detection
import app.safekeys.detection.Escalation
import app.safekeys.detection.RuleClassifier
import app.safekeys.detection.Severity

/**
 * What to do with a flagged incoming message.
 * @param show    update the conversation's notification
 * @param loud    make sound / heads-up (otherwise the update is silent)
 * @param severity severity to display (may be escalated for repeated bullying)
 * @param count   flagged messages in this conversation within the window
 */
data class AlertDecision(
    val show: Boolean,
    val loud: Boolean,
    val severity: Severity,
    val count: Int,
) {
    companion object {
        val NONE = AlertDecision(show = false, loud = false, severity = Severity.NONE, count = 0)
    }
}

/**
 * Flood control, all in memory and keyed by a hashed conversation id:
 *  - one notification per conversation, updated with a count (merging)
 *  - sound/heads-up at most once per [cooldownMs] per conversation,
 *    unless the severity goes up
 *  - [escalateAfter] low-severity messages within [windowMs] count as repeated bullying (MEDIUM)
 *  - muted conversations are skipped, except HIGH (danger: help info is always shown)
 */
class AlertPolicy(
    private val isMuted: (String) -> Boolean,
    /** Read on every evaluation, so a change in the settings applies right away. */
    private val threshold: () -> Float = { RuleClassifier.DEFAULT_THRESHOLD },
    private val cooldownMs: Long = 60_000L,
    private val windowMs: Long = 10 * 60_000L,
    private val escalateAfter: Int = 3,
) {
    private class State {
        val events = ArrayDeque<Pair<Long, Severity>>()
        var lastLoudAt = Long.MIN_VALUE
        var lastLoudSeverity = Severity.NONE
    }

    private val states = HashMap<String, State>()

    @Synchronized
    fun evaluate(conversationId: String, detection: Detection, now: Long): AlertDecision {
        if (!detection.isAlert(Escalation.effectiveThreshold(detection, threshold()))) return AlertDecision.NONE
        if (detection.severity != Severity.HIGH && isMuted(conversationId)) return AlertDecision.NONE

        val state = states.getOrPut(conversationId) { State() }
        while (state.events.isNotEmpty() && now - state.events.first().first > windowMs) {
            state.events.removeFirst()
        }

        var severity = detection.severity
        state.events.addLast(now to severity)
        val count = state.events.size

        if (severity == Severity.LOW && count >= escalateAfter) severity = Severity.MEDIUM
        val shown = maxOf(severity, state.events.maxOf { it.second })

        val firstTime = state.lastLoudAt == Long.MIN_VALUE
        val cooledDown = firstTime || now - state.lastLoudAt >= cooldownMs
        val escalated = shown > state.lastLoudSeverity
        val loud = cooledDown || escalated
        if (loud) {
            state.lastLoudAt = now
            state.lastLoudSeverity = shown
        }

        return AlertDecision(show = true, loud = loud, severity = shown, count = count)
    }

    /** Forget a conversation (e.g. after the user dismisses or mutes it). */
    @Synchronized
    fun reset(conversationId: String) {
        states.remove(conversationId)
    }
}
