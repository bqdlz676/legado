package io.legado.app.core.host.gestureswipe2

import io.legado.app.core.host.gestureswipe2.Gestureswipe2Host
import io.legado.app.core.host.gestureswipe2.Swipe2Direction
import io.legado.app.core.host.gestureswipe2.Swipe2Event
import io.legado.app.core.host.gestureswipe2.Swipe2Mark
import io.legado.app.core.host.gestureswipe2.Swipe2Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻页滑动判定单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Gestureswipe2HostTest {

    private fun host() = Gestureswipe2Host()

    @Test
    fun `initial state is none and empty`() {
        val h = host()
        assertEquals(Swipe2Direction.NONE, h.state.direction)
        assertEquals(0, h.state.displacementPx)
        assertEquals(0, h.state.velocityPxPerSec)
        assertFalse(h.state.effective)
        assertEquals(Swipe2Stage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `right swipe resolves right and effective`() {
        val h = host()
        h.handle(Swipe2Event.Track(100, 200, 0L, 300, 200, 200L))
        assertEquals(Swipe2Direction.RIGHT, h.state.direction)
        assertEquals(200, h.state.dx)
        assertEquals(200, h.state.displacementPx)
        assertEquals(1000, h.state.velocityPxPerSec)
        assertTrue(h.state.effective)
        assertEquals(Swipe2Stage.Ready, h.stage)
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `left swipe resolves left with negative dx`() {
        val h = host()
        h.handle(Swipe2Event.Track(300, 200, 0L, 100, 200, 200L))
        assertEquals(Swipe2Direction.LEFT, h.state.direction)
        assertEquals(-200, h.state.dx)
        assertEquals(200, h.state.displacementPx)
        assertTrue(h.state.effective)
    }

    @Test
    fun `down swipe resolves down`() {
        val h = host()
        h.handle(Swipe2Event.Track(100, 100, 0L, 100, 300, 200L))
        assertEquals(Swipe2Direction.DOWN, h.state.direction)
        assertEquals(200, h.state.dy)
        assertTrue(h.state.effective)
    }

    @Test
    fun `up swipe resolves up`() {
        val h = host()
        h.handle(Swipe2Event.Track(100, 300, 0L, 100, 100, 200L))
        assertEquals(Swipe2Direction.UP, h.state.direction)
        assertEquals(-200, h.state.dy)
        assertTrue(h.state.effective)
    }

    @Test
    fun `zero displacement stays none and rejected`() {
        val h = host()
        h.handle(Swipe2Event.Track(150, 150, 0L, 150, 150, 100L))
        assertEquals(Swipe2Direction.NONE, h.state.direction)
        assertEquals(0, h.state.displacementPx)
        assertFalse(h.state.effective)
        assertEquals(Swipe2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `short displacement below threshold is clamped`() {
        val h = host()
        h.handle(Swipe2Event.Track(100, 100, 0L, 110, 100, 100L))
        assertEquals(Swipe2Direction.RIGHT, h.state.direction)
        assertEquals(10, h.state.displacementPx)
        assertFalse(h.state.effective)
        assertEquals(Swipe2Mark.SHORT_DISPLACEMENT, h.lastMark)
        assertEquals(Swipe2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `slow velocity below threshold is slow mark`() {
        val h = host()
        h.handle(Swipe2Event.Track(100, 100, 0L, 200, 100, 2000L))
        assertEquals(100, h.state.displacementPx)
        assertEquals(50, h.state.velocityPxPerSec)
        assertFalse(h.state.effective)
        assertEquals(Swipe2Mark.SLOW_VELOCITY, h.lastMark)
    }

    @Test
    fun `velocity exactly threshold counts effective`() {
        val h = host()
        h.configure(minDistancePx = 30, minVelocityPxPerSec = 500)
        h.handle(Swipe2Event.Track(100, 100, 0L, 200, 100, 200L))
        assertEquals(500, h.state.velocityPxPerSec)
        assertTrue(h.state.effective)
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `displacement exactly threshold counts effective`() {
        val h = host()
        h.configure(minDistancePx = 50, minVelocityPxPerSec = 300)
        h.handle(Swipe2Event.Track(100, 100, 0L, 150, 100, 100L))
        assertEquals(50, h.state.displacementPx)
        assertTrue(h.state.effective)
    }

    @Test
    fun `zero duration fails as invalid`() {
        val h = host()
        h.handle(Swipe2Event.Track(100, 100, 100L, 300, 100, 100L))
        assertEquals(Swipe2Stage.Failed, h.stage)
        assertEquals(Swipe2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative duration fails as invalid`() {
        val h = host()
        h.handle(Swipe2Event.Track(100, 100, 200L, 300, 100, 100L))
        assertEquals(Swipe2Stage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `diagonal picks horizontal axis on tie broken by dx`() {
        val h = host()
        h.handle(Swipe2Event.Track(100, 100, 0L, 160, 140, 200L))
        assertEquals(Swipe2Direction.RIGHT, h.state.direction)
        assertEquals(60, h.state.dx)
        assertEquals(40, h.state.dy)
        assertEquals(60, h.state.displacementPx)
    }

    @Test
    fun `reset clears snapshot but keeps totals`() {
        val h = host()
        h.handle(Swipe2Event.Track(100, 200, 0L, 300, 200, 200L))
        h.handle(Swipe2Event.Reset)
        assertEquals(Swipe2Stage.Empty, h.stage)
        assertEquals(Swipe2Direction.NONE, h.state.direction)
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `negative configuration is ignored and defaults stand`() {
        val h = host()
        h.configure(minDistancePx = -1, minVelocityPxPerSec = -5)
        h.handle(Swipe2Event.Track(100, 200, 0L, 300, 200, 200L))
        assertTrue(h.state.effective)
        assertEquals(Swipe2Stage.Ready, h.stage)
    }

    @Test
    fun `速度整数截断到每秒整数`() {
        val h = host()
        h.handle(Swipe2Event.Track(0, 0, 0L, 100, 0, 300L))
        assertEquals(333, h.state.velocityPxPerSec)
        assertEquals(100, h.state.displacementPx)
    }

    @Test
    fun `综合批次有效短距重合非法分项计数回查`() {
        val h = host()
        h.handle(Swipe2Event.Track(100, 200, 0L, 300, 200, 200L))
        h.handle(Swipe2Event.Track(100, 100, 0L, 110, 100, 100L))
        h.handle(Swipe2Event.Track(100, 100, 100L, 300, 100, 100L))
        h.handle(Swipe2Event.Track(150, 150, 0L, 150, 150, 100L))
        val s = h.stats
        assertEquals(4, s.eventTotal)
        assertEquals(1, s.finishedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.deferredCount)
        assertEquals(0, s.placeholderCount)
    }
}
