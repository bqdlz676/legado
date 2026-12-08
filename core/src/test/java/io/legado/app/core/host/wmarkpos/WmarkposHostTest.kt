package io.legado.app.core.host.wmarkpos

import io.legado.app.core.host.wmarkpos.WmarkposEvent
import io.legado.app.core.host.wmarkpos.WmarkposHost
import io.legado.app.core.host.wmarkpos.WmarkposMark
import io.legado.app.core.host.wmarkpos.WmarkposStage
import io.legado.app.core.host.wmarkpos.WmarkposStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 水印落点单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 坐标按 col × pitchX / row × pitchY 整数口径钉死，旋转角棋盘交替 0 / 45 度。
 */
class WmarkposHostTest {

    private fun layout() = WmarkposEvent.SetLayout(300, 200, 60, 40, 20, 10, 0, 1L)

    private fun host() = WmarkposHost()

    @Test
    fun `fresh host starts empty at origin flat and unsafe`() {
        val h = host()
        assertEquals(WmarkposStage.Empty, h.stage)
        assertEquals(0, h.state.x)
        assertEquals(0, h.state.y)
        assertEquals(0, h.state.rotation)
        assertFalse(h.state.insideSafe)
    }

    @Test
    fun `index zero sits at origin inside safe with zero margin`() {
        val h = host()
        h.dispatch(layout())
        h.dispatch(WmarkposEvent.Locate(0, 1L))
        assertEquals(0, h.state.x)
        assertEquals(0, h.state.y)
        assertEquals(0, h.state.rotation)
        assertTrue(h.state.insideSafe)
        assertEquals(WmarkposStage.Ready, h.stage)
    }

    @Test
    fun `index one sits at first column tilted forty five`() {
        val h = host()
        h.dispatch(layout())
        h.dispatch(WmarkposEvent.Locate(1, 1L))
        assertEquals(80, h.state.x)
        assertEquals(0, h.state.y)
        assertEquals(45, h.state.rotation)
    }

    @Test
    fun `index two sits at second column flat`() {
        val h = host()
        h.dispatch(layout())
        h.dispatch(WmarkposEvent.Locate(2, 1L))
        assertEquals(160, h.state.x)
        assertEquals(0, h.state.y)
        assertEquals(0, h.state.rotation)
    }

    @Test
    fun `index four wraps to second row first column tilted forty five`() {
        val h = host()
        h.dispatch(layout())
        h.dispatch(WmarkposEvent.Locate(4, 1L))
        assertEquals(0, h.state.x)
        assertEquals(50, h.state.y)
        assertEquals(45, h.state.rotation)
    }

    @Test
    fun `locate before layout is rejected`() {
        val h = host()
        h.dispatch(WmarkposEvent.Locate(0, 1L))
        assertEquals(WmarkposStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(WmarkposMark.REJECTED, h.lastMark)
    }

    @Test
    fun `negative locate index fails with reason`() {
        val h = host()
        h.dispatch(layout())
        h.dispatch(WmarkposEvent.Locate(-1, 1L))
        assertEquals(WmarkposStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `index beyond total is rejected`() {
        val h = host()
        h.dispatch(layout())
        h.dispatch(WmarkposEvent.Locate(16, 1L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(WmarkposMark.REJECTED, h.lastMark)
    }

    @Test
    fun `negative canvas width fails`() {
        val h = host()
        h.dispatch(WmarkposEvent.SetLayout(-1, 200, 60, 40, 20, 10, 0, 1L))
        assertEquals(WmarkposStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `zero tile width fails`() {
        val h = host()
        h.dispatch(WmarkposEvent.SetLayout(300, 200, 0, 40, 20, 10, 0, 1L))
        assertEquals(WmarkposStage.Failed, h.stage)
        assertEquals(WmarkposMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative safe margin clamps to zero and counts clamped`() {
        val h = host()
        h.dispatch(WmarkposEvent.SetLayout(300, 200, 60, 40, 20, 10, -6, 1L))
        assertEquals(0, h.state.spec.safeMargin)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(WmarkposMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `negative gap clamps to zero`() {
        val h = host()
        h.dispatch(WmarkposEvent.SetLayout(300, 200, 60, 40, -20, -10, 0, 1L))
        assertEquals(0, h.state.spec.gapX)
        assertEquals(0, h.state.spec.gapY)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `sixteen margin pushes origin tile outside safe`() {
        val h = host()
        h.dispatch(WmarkposEvent.SetLayout(300, 200, 60, 40, 20, 10, 16, 1L))
        h.dispatch(WmarkposEvent.Locate(0, 1L))
        assertFalse(h.state.insideSafe)
        assertEquals(WmarkposMark.OUTSIDE, h.lastMark)
        assertEquals(1, h.stats.outsideCount)
        assertEquals(WmarkposStage.Degraded, h.stage)
    }

    @Test
    fun `inner tile stays inside safe with sixteen margin`() {
        val h = host()
        h.dispatch(WmarkposEvent.SetLayout(300, 200, 60, 40, 20, 10, 16, 1L))
        h.dispatch(WmarkposEvent.Locate(5, 1L))
        assertTrue(h.state.insideSafe)
        assertEquals(WmarkposStage.Ready, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(layout())
        h.dispatch(WmarkposEvent.Locate(0, 1L))
        h.dispatch(WmarkposEvent.Reset)
        assertEquals(WmarkposStage.Empty, h.stage)
        assertEquals(0, h.state.x)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `checkerboard rotation alternates flat and tilted`() {
        val h = host()
        h.dispatch(layout())
        val expected = mapOf(0 to 0, 1 to 45, 2 to 0, 3 to 45, 4 to 45, 5 to 0)
        for ((index, rotation) in expected) {
            h.dispatch(WmarkposEvent.Locate(index, 1L))
            assertEquals(rotation, h.state.rotation)
        }
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(layout())
        h.dispatch(WmarkposEvent.Locate(0, 1L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        // Layout 与 Locate 两事件各计 success 一次，共 2。
        assertEquals(2, snap["successCount"])
        val emptySnap = WmarkposStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
