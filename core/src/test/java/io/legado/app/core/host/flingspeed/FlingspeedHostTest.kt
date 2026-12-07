package io.legado.app.core.host.flingspeed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 惯性速度估算单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 全程整数运算，nowMs 由入参携带，不读系统时钟。
 */
class FlingspeedHostTest {

    @Test
    fun `fresh host starts empty with zero baseline`() {
        val h = FlingspeedHost()
        assertTrue(h.state is SpeedHostState.Empty)
        assertEquals(0, h.state.snapshot().velocityPxS)
        assertEquals(0L, h.state.snapshot().remainingPx)
    }

    @Test
    fun `positive measure yields exact velocity and remaining distance`() {
        val h = FlingspeedHost()
        h.dispatch(SpeedEvent.Measure(displacementPx = 100L, durationMs = 1000L, friction = 200, nowMs = 12_000L))
        val s = h.state.snapshot()
        assertTrue(h.state is SpeedHostState.Ready)
        assertEquals(100, s.velocityPxS)
        assertEquals(500L, s.remainingPx)
        assertEquals(1, s.direction)
        assertEquals(12_000L, s.nowMs)
    }

    @Test
    fun `negative displacement keeps signed velocity and direction`() {
        val h = FlingspeedHost()
        h.dispatch(SpeedEvent.Measure(displacementPx = -300L, durationMs = 1000L, friction = 200, nowMs = 1L))
        val s = h.state.snapshot()
        assertEquals(-300, s.velocityPxS)
        assertEquals(1500L, s.remainingPx)
        assertEquals(-1, s.direction)
    }

    @Test
    fun `zero displacement stays still with no remaining distance`() {
        val h = FlingspeedHost()
        h.dispatch(SpeedEvent.Measure(displacementPx = 0L, durationMs = 500L, friction = 200, nowMs = 2L))
        val s = h.state.snapshot()
        assertEquals(0, s.velocityPxS)
        assertEquals(0L, s.remainingPx)
        assertEquals(0, s.direction)
    }

    @Test
    fun `half second travel at friction five hundred matches integer ratio`() {
        val h = FlingspeedHost()
        h.dispatch(SpeedEvent.Measure(displacementPx = 500L, durationMs = 500L, friction = 500, nowMs = 3L))
        val s = h.state.snapshot()
        assertEquals(1000, s.velocityPxS)
        assertEquals(2000L, s.remainingPx)
    }

    @Test
    fun `zero duration is rejected and enters failed`() {
        val h = FlingspeedHost()
        h.dispatch(SpeedEvent.Measure(displacementPx = 100L, durationMs = 0L, friction = 200, nowMs = 4L))
        assertTrue(h.state is SpeedHostState.Failed)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(SpeedMark.REJECTED, h.mark)
    }

    @Test
    fun `negative duration is rejected`() {
        val h = FlingspeedHost()
        h.dispatch(SpeedEvent.Measure(displacementPx = 100L, durationMs = -16L, friction = 200, nowMs = 5L))
        assertTrue(h.state is SpeedHostState.Failed)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `friction below lower bound clamps to zero and caps remaining`() {
        val h = FlingspeedHost()
        h.dispatch(SpeedEvent.Measure(displacementPx = 100L, durationMs = 1000L, friction = -5, nowMs = 6L))
        val s = h.state.snapshot()
        assertTrue(h.state is SpeedHostState.Degraded)
        assertEquals(0, s.friction)
        assertEquals(SpeedSpec.MAX_REMAINING, s.remainingPx)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `friction above upper bound clamps to full stop with zero remaining`() {
        val h = FlingspeedHost()
        h.dispatch(SpeedEvent.Measure(displacementPx = 100L, durationMs = 1000L, friction = 1200, nowMs = 7L))
        val s = h.state.snapshot()
        assertTrue(h.state is SpeedHostState.Degraded)
        assertEquals(1000, s.friction)
        assertEquals(0L, s.remainingPx)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `full stop friction leaves zero remaining in ready state`() {
        val h = FlingspeedHost()
        h.dispatch(SpeedEvent.Measure(displacementPx = 240L, durationMs = 120L, friction = 1000, nowMs = 8L))
        val s = h.state.snapshot()
        assertTrue(h.state is SpeedHostState.Ready)
        assertEquals(0L, s.remainingPx)
        assertFalse(h.state is SpeedHostState.Degraded)
    }

    @Test
    fun `zero friction is unbounded and capped by maximum remaining`() {
        val h = FlingspeedHost()
        h.dispatch(SpeedEvent.Measure(displacementPx = 800L, durationMs = 200L, friction = 0, nowMs = 9L))
        val s = h.state.snapshot()
        assertTrue(h.state is SpeedHostState.Degraded)
        assertEquals(SpeedMark.UNBOUNDED, h.mark)
        assertEquals(SpeedSpec.MAX_REMAINING, s.remainingPx)
    }

    @Test
    fun `displacement beyond overflow guard enters failed`() {
        val h = FlingspeedHost()
        h.dispatch(SpeedEvent.Measure(displacementPx = SpeedSpec.MAX_DISPLACEMENT + 1L, durationMs = 1000L, friction = 200, nowMs = 10L))
        assertTrue(h.state is SpeedHostState.Failed)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty baseline`() {
        val h = FlingspeedHost()
        h.dispatch(SpeedEvent.Measure(displacementPx = 100L, durationMs = 1000L, friction = 200, nowMs = 11L))
        h.dispatch(SpeedEvent.Reset)
        assertTrue(h.state is SpeedHostState.Empty)
        assertEquals(0, h.state.snapshot().velocityPxS)
        assertEquals(0L, h.state.snapshot().remainingPx)
    }

    @Test
    fun `stats snapshot carries five stable keys`() {
        val h = FlingspeedHost()
        h.dispatch(SpeedEvent.Measure(displacementPx = 100L, durationMs = 1000L, friction = 200, nowMs = 12L))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["measureCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["clampedCount"])
    }

    private fun SpeedHostState.snapshot(): SpeedSnapshot = when (this) {
        is SpeedHostState.Ready -> snapshot
        is SpeedHostState.Degraded -> snapshot
        is SpeedHostState.Empty -> snapshot
        is SpeedHostState.Failed -> snapshot
    }
}
