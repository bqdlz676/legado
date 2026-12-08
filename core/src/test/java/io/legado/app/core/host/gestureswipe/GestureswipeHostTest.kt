package io.legado.app.core.host.gestureswipe

import io.legado.app.core.host.gestureswipe.GestureswipeHost
import io.legado.app.core.host.gestureswipe.SwipeDirection
import io.legado.app.core.host.gestureswipe.SwipeMark
import io.legado.app.core.host.gestureswipe.SwipeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 滑动方向与速度判定单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GestureswipeHostTest {

    private fun host() = GestureswipeHost()

    @Test
    fun `initial state is none with zero points`() {
        val h = host()
        assertEquals(SwipeDirection.NONE, h.state.direction)
        assertEquals(0, h.state.pointCount)
        assertFalse(h.state.effective)
        assertEquals(SwipeStage.Empty, h.stage)
    }

    @Test
    fun `right swipe resolves right and effective`() {
        val h = host()
        h.addPoint(100, 200, 0L)
        h.addPoint(300, 200, 200L)
        h.analyze()
        assertEquals(SwipeDirection.RIGHT, h.state.direction)
        assertEquals(200.0F, h.state.distancePx, 0.0001F)
        assertEquals(1.0F, h.state.velocityPxPerMs, 0.0001F)
        assertTrue(h.state.effective)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(SwipeStage.Ready, h.stage)
    }

    @Test
    fun `up swipe resolves up`() {
        val h = host()
        h.addPoint(200, 300, 0L)
        h.addPoint(200, 100, 200L)
        h.analyze()
        assertEquals(SwipeDirection.UP, h.state.direction)
        assertEquals(200.0F, h.state.distancePx, 0.0001F)
        assertTrue(h.state.effective)
    }

    @Test
    fun `down swipe resolves down`() {
        val h = host()
        h.addPoint(200, 100, 0L)
        h.addPoint(200, 300, 200L)
        h.analyze()
        assertEquals(SwipeDirection.DOWN, h.state.direction)
        assertTrue(h.state.effective)
    }

    @Test
    fun `left swipe resolves left`() {
        val h = host()
        h.addPoint(300, 200, 0L)
        h.addPoint(100, 200, 200L)
        h.analyze()
        assertEquals(SwipeDirection.LEFT, h.state.direction)
        assertTrue(h.state.effective)
    }

    @Test
    fun `diagonal prefers horizontal axis`() {
        val h = host()
        h.addPoint(0, 0, 0L)
        h.addPoint(150, 100, 200L)
        h.analyze()
        assertEquals(SwipeDirection.RIGHT, h.state.direction)
        assertTrue(h.state.effective)
    }

    @Test
    fun `distance exactly at minimum threshold stays effective`() {
        val h = host()
        h.configure(minDistancePx = 50.0F, minVelocityPxPerMs = 0.2F)
        h.addPoint(0, 0, 0L)
        h.addPoint(50, 0, 100L)
        h.analyze()
        assertEquals(50.0F, h.state.distancePx, 0.0001F)
        assertTrue(h.state.effective)
        assertEquals(SwipeMark.SWIPE, h.lastMark)
    }

    @Test
    fun `zero movement resolves none and not effective`() {
        val h = host()
        h.addPoint(200, 200, 10L)
        h.addPoint(200, 200, 30L)
        h.analyze()
        assertEquals(SwipeDirection.NONE, h.state.direction)
        assertEquals(0.0F, h.state.velocityPxPerMs, 0.0001F)
        assertFalse(h.state.effective)
    }

    @Test
    fun `slow swipe below velocity threshold is slow`() {
        val h = host()
        h.addPoint(0, 0, 0L)
        h.addPoint(100, 0, 1000L)
        h.analyze()
        assertFalse(h.state.effective)
        assertEquals(SwipeMark.SLOW, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(SwipeStage.Degraded, h.stage)
    }

    @Test
    fun `short swipe below distance threshold is short`() {
        val h = host()
        h.addPoint(0, 0, 0L)
        h.addPoint(10, 0, 50L)
        h.analyze()
        assertFalse(h.state.effective)
        assertEquals(SwipeMark.SHORT, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `analyze with single point is rejected`() {
        val h = host()
        h.addPoint(50, 50, 10L)
        h.analyze()
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(SwipeMark.REJECTED, h.lastMark)
        assertEquals(SwipeStage.Empty, h.stage)
    }

    @Test
    fun `non positive duration lands failed and invalid`() {
        val h = host()
        h.addPoint(100, 100, 100L)
        h.addPoint(120, 100, 50L)
        h.analyze()
        assertEquals(SwipeStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative threshold lands failed`() {
        val h = host()
        h.configure(minDistancePx = -1.0F, minVelocityPxPerMs = 0.2F)
        assertEquals(SwipeStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative point time lands failed`() {
        val h = host()
        h.addPoint(100, 100, -5L)
        assertEquals(SwipeStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset restores empty snapshot`() {
        val h = host()
        h.addPoint(0, 0, 0L)
        h.addPoint(100, 0, 100L)
        h.analyze()
        h.dispatch(SwipeEvent.Reset)
        assertEquals(SwipeDirection.NONE, h.state.direction)
        assertEquals(0, h.state.pointCount)
        assertEquals(SwipeStage.Empty, h.stage)
    }

    @Test
    fun `snapshot keeps zero deferred and placeholder`() {
        val h = host()
        h.addPoint(0, 0, 0L)
        h.addPoint(100, 0, 100L)
        h.analyze()
        val snap = h.stats.snapshot()
        assertEquals(0, snap["deferredCount"])
        assertEquals(0, snap["placeholderCount"])
    }

    @Test
    fun `速度恰达阈值仍判有效`() {
        val h = host()
        h.addPoint(0, 0, 0L)
        h.addPoint(50, 0, 250L)
        h.analyze()
        assertEquals(0.2F, h.state.velocityPxPerMs, 0.0001F)
        assertTrue(h.state.effective)
        assertEquals(SwipeMark.SWIPE, h.lastMark)
    }

    @Test
    fun `综合批次有效短距拒收非法分项计数回查`() {
        val h = host()
        h.addPoint(0, 0, 0L)
        h.addPoint(300, 0, 200L)
        h.analyze()
        h.dispatch(SwipeEvent.Reset)
        h.addPoint(0, 0, 0L)
        h.addPoint(10, 0, 50L)
        h.analyze()
        h.dispatch(SwipeEvent.Reset)
        h.analyze()
        h.addPoint(50, 50, -5L)
        val s = h.stats
        assertEquals(10, s.eventTotal)
        assertEquals(1, s.finishedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.deferredCount)
        assertEquals(0, s.placeholderCount)
    }
}
