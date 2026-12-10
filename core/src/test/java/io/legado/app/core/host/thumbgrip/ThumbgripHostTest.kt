package io.legado.app.core.host.thumbgrip

import io.legado.app.core.host.thumbgrip.GripEvent
import io.legado.app.core.host.thumbgrip.GripMark
import io.legado.app.core.host.thumbgrip.GripStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 滑块抓取拖动纯 JVM 单测：偏移、新中心与吸附阈值逐条断言具体值。
 */
class ThumbgripHostTest {

    private fun host() = ThumbgripHost()

    private fun configure(h: ThumbgripHost) {
        h.dispatch(GripEvent.Configure(thumbWidth = 40, trackLength = 200, snapThreshold = 8))
    }

    @Test
    fun `initial state empty with zero center`() {
        val h = host()
        assertEquals(0, h.frame.center)
        assertFalse(h.frame.gripped)
        assertEquals(GripStage.Empty, h.stage)
    }

    @Test
    fun `valid configure parks center at track half`() {
        val h = host()
        configure(h)
        assertEquals(100, h.frame.center)
        assertEquals(100, h.frame.oldCenter)
        assertFalse(h.frame.gripped)
        assertEquals(GripStage.Ready, h.stage)
    }

    @Test
    fun `press at center records zero offset and grips`() {
        val h = host()
        configure(h)
        h.dispatch(GripEvent.Press(pressX = 100, nowMs = 0L))
        assertEquals(0, h.frame.grabOffset)
        assertTrue(h.frame.gripped)
    }

    @Test
    fun `press right inside records positive offset`() {
        val h = host()
        configure(h)
        h.dispatch(GripEvent.Press(pressX = 110, nowMs = 0L))
        assertEquals(10, h.frame.grabOffset)
        assertTrue(h.frame.gripped)
    }

    @Test
    fun `press left inside records negative offset`() {
        val h = host()
        configure(h)
        h.dispatch(GripEvent.Press(pressX = 90, nowMs = 0L))
        assertEquals(-10, h.frame.grabOffset)
        assertTrue(h.frame.gripped)
    }

    @Test
    fun `press outside right rejects grip and degrades`() {
        val h = host()
        configure(h)
        h.dispatch(GripEvent.Press(pressX = 130, nowMs = 0L))
        assertFalse(h.frame.gripped)
        assertEquals(GripMark.OUTSIDE, h.lastMark)
        assertEquals(1, h.stats.outsideCount)
        assertEquals(GripStage.Degraded, h.stage)
    }

    @Test
    fun `press outside left rejects grip`() {
        val h = host()
        configure(h)
        h.dispatch(GripEvent.Press(pressX = 60, nowMs = 0L))
        assertFalse(h.frame.gripped)
        assertEquals(GripMark.OUTSIDE, h.lastMark)
    }

    @Test
    fun `drag right moves center by pointer delta`() {
        val h = host()
        configure(h)
        h.dispatch(GripEvent.Press(pressX = 110, nowMs = 0L))
        h.dispatch(GripEvent.Drag(pointerX = 150, nowMs = 0L))
        assertEquals(140, h.frame.center)
        assertFalse(h.frame.snapped)
        assertEquals(1, h.stats.dragCount)
    }

    @Test
    fun `drag beyond right edge clamps to max center`() {
        val h = host()
        configure(h)
        h.dispatch(GripEvent.Press(pressX = 110, nowMs = 0L))
        h.dispatch(GripEvent.Drag(pointerX = 300, nowMs = 0L))
        assertEquals(180, h.frame.center)
    }

    @Test
    fun `micro drag within threshold snaps back`() {
        val h = host()
        configure(h)
        h.dispatch(GripEvent.Press(pressX = 100, nowMs = 0L))
        h.dispatch(GripEvent.Drag(pointerX = 105, nowMs = 0L))
        assertTrue(h.frame.snapped)
        assertEquals(100, h.frame.center)
        assertEquals(GripMark.SNAP, h.lastMark)
        assertEquals(1, h.stats.snapCount)
    }

    @Test
    fun `drag beyond threshold keeps new center`() {
        val h = host()
        configure(h)
        h.dispatch(GripEvent.Press(pressX = 100, nowMs = 0L))
        h.dispatch(GripEvent.Drag(pointerX = 120, nowMs = 0L))
        assertEquals(120, h.frame.center)
        assertFalse(h.frame.snapped)
    }

    @Test
    fun `release clears grip`() {
        val h = host()
        configure(h)
        h.dispatch(GripEvent.Press(pressX = 100, nowMs = 0L))
        h.dispatch(GripEvent.Release(nowMs = 0L))
        assertFalse(h.frame.gripped)
        assertEquals(0, h.frame.grabOffset)
    }

    @Test
    fun `drag without press stays off`() {
        val h = host()
        configure(h)
        h.dispatch(GripEvent.Drag(pointerX = 140, nowMs = 0L))
        assertEquals(GripMark.OFF, h.lastMark)
        assertEquals(100, h.frame.center)
    }

    @Test
    fun `zero thumb width fails configure`() {
        val h = host()
        h.dispatch(GripEvent.Configure(thumbWidth = 0, trackLength = 200))
        assertEquals(GripStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `track shorter than thumb fails configure`() {
        val h = host()
        h.dispatch(GripEvent.Configure(thumbWidth = 60, trackLength = 40))
        assertEquals(GripStage.Failed, h.stage)
        assertEquals(GripMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative snap threshold fails configure`() {
        val h = host()
        h.dispatch(GripEvent.Configure(thumbWidth = 40, trackLength = 200, snapThreshold = -1))
        assertEquals(GripStage.Failed, h.stage)
    }

    @Test
    fun `event total and drag count accumulate`() {
        val h = host()
        configure(h)
        h.dispatch(GripEvent.Press(pressX = 100, nowMs = 0L))
        h.dispatch(GripEvent.Drag(pointerX = 130, nowMs = 0L))
        h.dispatch(GripEvent.Release(nowMs = 0L))
        assertEquals(4, h.stats.eventTotal)
        assertEquals(1, h.stats.dragCount)
    }
}
