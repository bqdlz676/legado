package io.legado.app.core.host.locktimeout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 时效判定层单测：逐条对照判据，断言均为具体值——改坏行为即变红。
 */
class LocktimeoutHostTest {

    private val base = 1_000_000L

    @Test
    fun `fresh host has no activity and zero remaining`() {
        val h = LocktimeoutHost()
        assertEquals(LocktimeoutStage.Empty, h.stage)
        assertEquals(TimeoutReason.NO_ACTIVITY, h.state.reason)
        assertEquals(0L, h.state.remainingGraceSec)
        assertFalse(h.state.locked)
    }

    @Test
    fun `activity refreshes full foreground grace`() {
        val h = LocktimeoutHost()
        h.dispatch(LocktimeoutEvent.Activity(base))
        assertEquals(LocktimeoutStage.Ready, h.stage)
        assertEquals(300L, h.state.remainingGraceSec)
        assertEquals(TimeoutReason.OK, h.state.reason)
    }

    @Test
    fun `poll after one hundred seconds keeps two hundred remaining`() {
        val h = LocktimeoutHost()
        h.dispatch(LocktimeoutEvent.Activity(base))
        h.dispatch(LocktimeoutEvent.Poll(base + 100_000L))
        assertEquals(200L, h.state.remainingGraceSec)
        assertEquals(TimeoutReason.OK, h.state.reason)
        assertEquals(1, h.state.tickCount)
        assertFalse(h.state.locked)
    }

    @Test
    fun `poll near expiry is pending degraded`() {
        val h = LocktimeoutHost()
        h.dispatch(LocktimeoutEvent.Activity(base))
        h.dispatch(LocktimeoutEvent.Poll(base + 290_000L))
        assertEquals(10L, h.state.remainingGraceSec)
        assertEquals(TimeoutReason.PENDING, h.state.reason)
        assertEquals(LocktimeoutStage.Degraded, h.stage)
    }

    @Test
    fun `elapsed exactly three hundred seconds locks`() {
        val h = LocktimeoutHost()
        h.dispatch(LocktimeoutEvent.Activity(base))
        h.dispatch(LocktimeoutEvent.Poll(base + 300_000L))
        assertTrue(h.state.locked)
        assertEquals(TimeoutReason.LOCKED, h.state.reason)
        assertEquals(0L, h.state.remainingGraceSec)
    }

    @Test
    fun `elapsed beyond grace stays locked`() {
        val h = LocktimeoutHost()
        h.dispatch(LocktimeoutEvent.Activity(base))
        h.dispatch(LocktimeoutEvent.Poll(base + 301_000L))
        assertTrue(h.state.locked)
        assertEquals(TimeoutReason.LOCKED, h.state.reason)
    }

    @Test
    fun `background uses thirty second grace and background locks`() {
        val h = LocktimeoutHost()
        h.dispatch(LocktimeoutEvent.Activity(base))
        h.dispatch(LocktimeoutEvent.SwitchBackground(base))
        h.dispatch(LocktimeoutEvent.Poll(base + 31_000L))
        assertTrue(h.state.locked)
        assertEquals(TimeoutReason.BACKGROUND_LOCK, h.state.reason)
        assertTrue(h.state.inBackground)
    }

    @Test
    fun `switch foreground restores foreground grace accounting`() {
        val h = LocktimeoutHost()
        h.dispatch(LocktimeoutEvent.Activity(base))
        h.dispatch(LocktimeoutEvent.SwitchBackground(base + 10_000L))
        h.dispatch(LocktimeoutEvent.SwitchForeground(base + 20_000L))
        h.dispatch(LocktimeoutEvent.Poll(base + 200_000L))
        assertFalse(h.state.locked)
        assertEquals(100L, h.state.remainingGraceSec)
        assertEquals(TimeoutReason.OK, h.state.reason)
        assertEquals(2, h.stats.backgroundSwitchCount)
    }

    @Test
    fun `new activity unlocks after lock`() {
        val h = LocktimeoutHost()
        h.dispatch(LocktimeoutEvent.Activity(base))
        h.dispatch(LocktimeoutEvent.Poll(base + 301_000L))
        assertTrue(h.state.locked)
        h.dispatch(LocktimeoutEvent.Activity(base + 320_000L))
        assertFalse(h.state.locked)
        assertEquals(300L, h.state.remainingGraceSec)
        assertEquals(TimeoutReason.OK, h.state.reason)
    }

    @Test
    fun `relock now forces locked state`() {
        val h = LocktimeoutHost()
        h.dispatch(LocktimeoutEvent.Activity(base))
        h.dispatch(LocktimeoutEvent.RelockNow(base + 5_000L))
        assertTrue(h.state.locked)
        assertEquals(TimeoutReason.LOCKED, h.state.reason)
        assertEquals(1, h.stats.lockedCount)
    }

    @Test
    fun `clock skew enters failed`() {
        val h = LocktimeoutHost()
        h.dispatch(LocktimeoutEvent.Activity(base))
        h.dispatch(LocktimeoutEvent.Poll(base - 100L))
        assertEquals(LocktimeoutStage.Failed, h.stage)
        assertEquals(TimeoutReason.CLOCK_SKEW, h.state.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed host rejects further activity`() {
        val h = LocktimeoutHost()
        h.dispatch(LocktimeoutEvent.Activity(base))
        h.dispatch(LocktimeoutEvent.Poll(base - 100L))
        h.dispatch(LocktimeoutEvent.Activity(base + 10_000L))
        assertEquals(LocktimeoutStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty no activity`() {
        val h = LocktimeoutHost()
        h.dispatch(LocktimeoutEvent.Activity(base))
        h.dispatch(LocktimeoutEvent.Poll(base + 50_000L))
        h.dispatch(LocktimeoutEvent.Reset)
        assertEquals(LocktimeoutStage.Empty, h.stage)
        assertEquals(TimeoutReason.NO_ACTIVITY, h.state.reason)
        assertEquals(-1L, h.state.lastActivityMs)
        assertEquals(0, h.state.tickCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = LocktimeoutHost()
        h.dispatch(LocktimeoutEvent.Activity(base))
        h.dispatch(LocktimeoutEvent.Poll(base + 10_000L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["pollCount"])
        assertTrue(LocktimeoutStats.Empty.snapshot().values.all { it == 0 })
    }
}
