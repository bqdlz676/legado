package io.legado.app.core.host.pageslider

import io.legado.app.core.host.pageslider.PageSliderEvent
import io.legado.app.core.host.pageslider.PageSliderHost
import io.legado.app.core.host.pageslider.PageSliderMark
import io.legado.app.core.host.pageslider.PageSliderStage
import io.legado.app.core.host.pageslider.PageSliderStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页码滑条状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PageSliderHostTest {

    private fun hostWithRange(min: Int = 0, max: Int = 100, step: Int = 10): PageSliderHost {
        val h = PageSliderHost()
        h.dispatch(PageSliderEvent.SetRange(min, max, step))
        return h
    }

    @Test
    fun `fresh host starts in empty stage with default range`() {
        val h = PageSliderHost()
        assertEquals(PageSliderStage.Empty, h.stage)
        assertEquals(0, h.slider.min)
        assertEquals(1, h.slider.max)
        assertEquals(1, h.slider.step)
        assertFalse(h.slider.dragging)
    }

    @Test
    fun `valid set range lands ready with configured bounds`() {
        val h = hostWithRange(0, 100, 10)
        assertEquals(PageSliderStage.Ready, h.stage)
        assertEquals(0, h.slider.min)
        assertEquals(100, h.slider.max)
        assertEquals(10, h.slider.step)
    }

    @Test
    fun `negative min falls back to zero one and counts invalid`() {
        val h = PageSliderHost()
        h.dispatch(PageSliderEvent.SetRange(-1, 10, 1))
        assertEquals(0, h.slider.min)
        assertEquals(1, h.slider.max)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(PageSliderMark.INVALID, h.lastMark)
        assertEquals(PageSliderStage.Degraded, h.stage)
    }

    @Test
    fun `max not greater than min falls back and counts invalid`() {
        val h = PageSliderHost()
        h.dispatch(PageSliderEvent.SetRange(5, 5, 1))
        assertEquals(0, h.slider.min)
        assertEquals(1, h.slider.max)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `non positive step falls back to one and counts invalid`() {
        val h = PageSliderHost()
        h.dispatch(PageSliderEvent.SetRange(0, 10, 0))
        assertEquals(1, h.slider.step)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `seek below min clamps to min and counts clamped`() {
        val h = hostWithRange()
        h.dispatch(PageSliderEvent.Seek(-5))
        assertEquals(0, h.slider.value)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(PageSliderMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `seek above max clamps to max`() {
        val h = hostWithRange()
        h.dispatch(PageSliderEvent.Seek(150))
        assertEquals(100, h.slider.value)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `seek snaps down to step multiple and counts snapped`() {
        val h = hostWithRange()
        h.dispatch(PageSliderEvent.Seek(27))
        assertEquals(20, h.slider.value)
        assertEquals(1, h.stats.snappedCount)
        assertEquals(PageSliderMark.SNAPPED, h.lastMark)
    }

    @Test
    fun `nudge at upper boundary is rejected and unchanged`() {
        val h = hostWithRange()
        h.dispatch(PageSliderEvent.Seek(100))
        val before = h.slider.value
        h.dispatch(PageSliderEvent.Nudge(1))
        assertEquals(before, h.slider.value)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PageSliderMark.REJECTED, h.lastMark)
    }

    @Test
    fun `nudge at lower boundary is rejected and unchanged`() {
        val h = hostWithRange()
        h.dispatch(PageSliderEvent.Seek(0))
        h.dispatch(PageSliderEvent.Nudge(-1))
        assertEquals(0, h.slider.value)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `nudge moves one step upward`() {
        val h = hostWithRange()
        h.dispatch(PageSliderEvent.Seek(20))
        h.dispatch(PageSliderEvent.Nudge(1))
        assertEquals(30, h.slider.value)
    }

    @Test
    fun `nudge moves one step downward`() {
        val h = hostWithRange()
        h.dispatch(PageSliderEvent.Seek(30))
        h.dispatch(PageSliderEvent.Nudge(-1))
        assertEquals(20, h.slider.value)
    }

    @Test
    fun `nudge rejected while dragging but seek allowed`() {
        val h = hostWithRange()
        h.dispatch(PageSliderEvent.BeginDrag)
        h.dispatch(PageSliderEvent.Nudge(1))
        assertEquals(1, h.stats.rejectedCount)
        assertTrue(h.slider.dragging)
        h.dispatch(PageSliderEvent.Seek(40))
        assertEquals(40, h.slider.value)
        assertTrue(h.slider.dragging)
    }

    @Test
    fun `begin and end drag toggle dragging flag`() {
        val h = hostWithRange()
        h.dispatch(PageSliderEvent.BeginDrag)
        assertTrue(h.slider.dragging)
        h.dispatch(PageSliderEvent.EndDrag)
        assertFalse(h.slider.dragging)
    }

    @Test
    fun `reset returns to empty default snapshot`() {
        val h = hostWithRange()
        h.dispatch(PageSliderEvent.Reset)
        assertEquals(PageSliderStage.Empty, h.stage)
        assertEquals(0, h.slider.min)
        assertEquals(1, h.slider.max)
        assertEquals(1, h.slider.step)
        assertFalse(h.slider.dragging)
    }

    @Test
    fun `stats snapshot carries stable keys and empty companion is all zero`() {
        val h = hostWithRange()
        h.dispatch(PageSliderEvent.Seek(27))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["snappedCount"])
        val empty = PageSliderStats.Empty.snapshot()
        assertEquals(0, empty["eventTotal"])
        assertEquals(0, empty["rejectedCount"])
        assertEquals(0, empty["invalidCount"])
        assertEquals(0, empty["clampedCount"])
        assertEquals(0, empty["snappedCount"])
    }

    @Test
    fun `nudge with zero direction is rejected`() {
        val h = hostWithRange()
        h.dispatch(PageSliderEvent.Seek(20))
        val before = h.slider.value
        h.dispatch(PageSliderEvent.Nudge(0))
        assertEquals(before, h.slider.value)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PageSliderMark.REJECTED, h.lastMark)
    }

    @Test
    fun `ready leaves reason and hint null`() {
        val h = hostWithRange()
        assertEquals(PageSliderMark.PLAIN, h.lastMark)
        assertEquals(null, h.reason)
        assertEquals(null, h.lastHint)

        h.dispatch(PageSliderEvent.Reset)
        assertEquals(null, h.reason)
        assertEquals(null, h.lastHint)
    }
}
