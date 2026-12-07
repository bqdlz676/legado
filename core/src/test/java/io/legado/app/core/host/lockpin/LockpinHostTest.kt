package io.legado.app.core.host.lockpin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 口令校验判定层单测：逐条对照判据，断言均为具体值——改坏行为即变红。
 */
class LockpinHostTest {

    @Test
    fun `fresh host starts empty with no reference`() {
        val h = LockpinHost()
        assertEquals(LockpinStage.Empty, h.stage)
        assertEquals("", h.state.reference)
        assertFalse(h.state.matched)
    }

    @Test
    fun `strong four digit reference loads ready`() {
        val h = LockpinHost()
        h.dispatch(LockpinEvent.SetReference("4829"))
        assertEquals(LockpinStage.Ready, h.stage)
        assertEquals("4829", h.state.reference)
        assertFalse(h.state.weak)
    }

    @Test
    fun `matching pin checks out ok`() {
        val h = LockpinHost()
        h.dispatch(LockpinEvent.SetReference("4829"))
        h.dispatch(LockpinEvent.Check("4829"))
        assertTrue(h.state.matched)
        assertEquals(PinReason.OK, h.state.reason)
        assertEquals(1, h.stats.matchedCount)
        assertEquals(1, h.state.attemptCount)
    }

    @Test
    fun `whitespace is stripped before comparison`() {
        val h = LockpinHost()
        h.dispatch(LockpinEvent.SetReference("482 9"))
        assertEquals("4829", h.state.reference)
        h.dispatch(LockpinEvent.Check(" 4829 "))
        assertTrue(h.state.matched)
        assertEquals("4829", h.state.normalizedInput)
    }

    @Test
    fun `non digit character is rejected`() {
        val h = LockpinHost()
        h.dispatch(LockpinEvent.SetReference("4829"))
        h.dispatch(LockpinEvent.Check("482a"))
        assertEquals(PinReason.NON_DIGIT, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `pin shorter than four is rejected`() {
        val h = LockpinHost()
        h.dispatch(LockpinEvent.SetReference("4829"))
        h.dispatch(LockpinEvent.Check("123"))
        assertEquals(PinReason.TOO_SHORT, h.state.reason)
    }

    @Test
    fun `pin longer than eight is rejected`() {
        val h = LockpinHost()
        h.dispatch(LockpinEvent.SetReference("4829"))
        h.dispatch(LockpinEvent.Check("123456789"))
        assertEquals(PinReason.TOO_LONG, h.state.reason)
    }

    @Test
    fun `blank only input is rejected empty`() {
        val h = LockpinHost()
        h.dispatch(LockpinEvent.SetReference("4829"))
        h.dispatch(LockpinEvent.Check("   "))
        assertEquals(PinReason.EMPTY, h.state.reason)
    }

    @Test
    fun `repeated digit reference flagged weak and degraded`() {
        val h = LockpinHost()
        h.dispatch(LockpinEvent.SetReference("1111"))
        assertTrue(h.state.weak)
        assertEquals(LockpinStage.Degraded, h.stage)
        assertEquals(1, h.stats.weakCount)
    }

    @Test
    fun `ascending sequence flagged weak`() {
        val h = LockpinHost()
        h.dispatch(LockpinEvent.SetReference("1234"))
        assertTrue(h.state.weak)
        assertEquals(PinReason.OK, h.state.reason)
    }

    @Test
    fun `descending sequence flagged weak`() {
        val h = LockpinHost()
        h.dispatch(LockpinEvent.SetReference("4321"))
        assertTrue(h.state.weak)
    }

    @Test
    fun `different pin is mismatch`() {
        val h = LockpinHost()
        h.dispatch(LockpinEvent.SetReference("4829"))
        h.dispatch(LockpinEvent.Check("4828"))
        assertEquals(PinReason.MISMATCH, h.state.reason)
        assertFalse(h.state.matched)
        assertEquals(1, h.stats.mismatchCount)
    }

    @Test
    fun `check before reference reports no reference`() {
        val h = LockpinHost()
        h.dispatch(LockpinEvent.Check("4829"))
        assertEquals(PinReason.NO_REFERENCE, h.state.reason)
        assertEquals(LockpinStage.Empty, h.stage)
    }

    @Test
    fun `five consecutive mismatches enter failed lockout`() {
        val h = LockpinHost()
        h.dispatch(LockpinEvent.SetReference("4829"))
        repeat(5) { h.dispatch(LockpinEvent.Check("4828")) }
        assertEquals(LockpinStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        h.dispatch(LockpinEvent.Check("4829"))
        assertFalse(h.state.matched)
    }

    @Test
    fun `reset clears reference attempts and lockout`() {
        val h = LockpinHost()
        h.dispatch(LockpinEvent.SetReference("4829"))
        repeat(5) { h.dispatch(LockpinEvent.Check("4828")) }
        h.dispatch(LockpinEvent.Reset)
        assertEquals(LockpinStage.Empty, h.stage)
        assertEquals("", h.state.reference)
        assertEquals(0, h.state.attemptCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = LockpinHost()
        h.dispatch(LockpinEvent.SetReference("4829"))
        h.dispatch(LockpinEvent.Check("4829"))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["matchedCount"])
        assertTrue(LockpinStats.Empty.snapshot().values.all { it == 0 })
    }
}
