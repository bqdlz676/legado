package io.legado.app.core.host.readerscrollbar

import io.legado.app.core.host.readerscrollbar.ReaderScrollbarHost
import io.legado.app.core.host.readerscrollbar.ScrollbarEvent
import io.legado.app.core.host.readerscrollbar.ScrollbarMark
import io.legado.app.core.host.readerscrollbar.ScrollbarStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读器滚动条状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReaderScrollbarHostTest {

    private fun host() = ReaderScrollbarHost()

    @Test
    fun `initial state is empty and hidden at zero offset`() {
        val h = host()
        assertEquals(ScrollbarStage.Empty, h.stage)
        assertEquals(0, h.state.offset)
        assertFalse(h.state.thumbVisible)
        assertFalse(h.state.dragging)
    }

    @Test
    fun `measure content no taller than viewport hides thumb at zero offset`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 100, viewport = 100))
        assertFalse(h.state.thumbVisible)
        assertEquals(0, h.state.offset)
        assertEquals(1, h.stats.hiddenCount)
        assertEquals(ScrollbarMark.HIDDEN, h.lastMark)
    }

    @Test
    fun `measure tall content becomes ready and visible`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 900, viewport = 300))
        assertTrue(h.state.thumbVisible)
        assertEquals(ScrollbarStage.Ready, h.stage)
    }

    @Test
    fun `scroll below top clamps to zero and degrades`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 900, viewport = 300))
        h.dispatch(ScrollbarEvent.Scroll(offset = -40))
        assertEquals(0, h.state.offset)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ScrollbarStage.Degraded, h.stage)
        assertEquals(ScrollbarMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `scroll above bottom clamps to upper bound`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 900, viewport = 300))
        h.dispatch(ScrollbarEvent.Scroll(offset = 700))
        assertEquals(600, h.state.offset)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `scroll while dragging is rejected and offset untouched`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 900, viewport = 300))
        h.dispatch(ScrollbarEvent.BeginDrag)
        h.dispatch(ScrollbarEvent.Scroll(offset = 120))
        assertEquals(0, h.state.offset)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ScrollbarMark.REJECTED, h.lastMark)
    }

    @Test
    fun `begin drag marks dragging on measurable content`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 900, viewport = 300))
        h.dispatch(ScrollbarEvent.BeginDrag)
        assertTrue(h.state.dragging)
    }

    @Test
    fun `drag to in-range offset updates position`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 900, viewport = 300))
        h.dispatch(ScrollbarEvent.BeginDrag)
        h.dispatch(ScrollbarEvent.DragTo(offset = 240))
        assertEquals(240, h.state.offset)
        assertEquals(ScrollbarMark.PLAIN, h.lastMark)
    }

    @Test
    fun `drag to rejected when not dragging`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 900, viewport = 300))
        h.dispatch(ScrollbarEvent.DragTo(offset = 120))
        assertEquals(0, h.state.offset)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `end drag clears dragging flag`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 900, viewport = 300))
        h.dispatch(ScrollbarEvent.BeginDrag)
        h.dispatch(ScrollbarEvent.EndDrag)
        assertFalse(h.state.dragging)
    }

    @Test
    fun `thumb height falls back to minimum twenty four pixels`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 100, viewport = 10))
        assertEquals(ReaderScrollbarHost.MIN_THUMB, h.thumbHeight)
    }

    @Test
    fun `thumb height follows viewport squared over content`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 900, viewport = 300))
        assertEquals(100, h.thumbHeight)
    }

    @Test
    fun `zero content triggers divide by zero guard and degrades`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 0, viewport = 300))
        assertEquals(1, h.stats.guardCount)
        assertEquals(ScrollbarStage.Degraded, h.stage)
        assertEquals(ScrollbarMark.GUARD, h.lastMark)
        assertFalse(h.state.thumbVisible)
    }

    @Test
    fun `progress is zero when scroll span denominator is zero`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 100, viewport = 100))
        assertEquals(0.0, h.progress, 0.0001)
    }

    @Test
    fun `progress computes offset over scroll span`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 900, viewport = 300))
        h.dispatch(ScrollbarEvent.Scroll(offset = 300))
        assertEquals(0.5, h.progress, 0.0001)
    }

    @Test
    fun `reset restores empty snapshot while stats are retained`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 900, viewport = 300))
        h.dispatch(ScrollbarEvent.Scroll(offset = 700))
        h.dispatch(ScrollbarEvent.Reset)
        assertEquals(ScrollbarStage.Empty, h.stage)
        assertEquals(0, h.state.offset)
        assertFalse(h.state.thumbVisible)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `scroll and drag rejected before measure`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Scroll(offset = 120))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.state.offset)
        assertEquals(ScrollbarStage.Empty, h.stage)
        assertEquals(ScrollbarMark.REJECTED, h.lastMark)

        val b = host()
        b.dispatch(ScrollbarEvent.BeginDrag)
        assertEquals(1, b.stats.rejectedCount)

        val short = host()
        short.dispatch(ScrollbarEvent.Measure(content = 100, viewport = 100))
        short.dispatch(ScrollbarEvent.BeginDrag)
        assertEquals(1, short.stats.rejectedCount)
        assertFalse(short.state.dragging)
    }

    @Test
    fun `drag to out of range clamps and event total`() {
        val h = host()
        h.dispatch(ScrollbarEvent.Measure(content = 900, viewport = 300))
        h.dispatch(ScrollbarEvent.BeginDrag)
        h.dispatch(ScrollbarEvent.DragTo(offset = 700))
        assertEquals(600, h.state.offset)
        assertEquals(ScrollbarMark.CLAMPED, h.lastMark)
        assertEquals(1.0, h.progress, 0.0001)
        assertEquals(3, h.stats.eventTotal)
    }
}
