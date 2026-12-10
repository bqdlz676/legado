package io.legado.app.core.host.embosspat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图案排布纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class EmbosspatHostTest {

    private fun host() = EmbosspatHost()

    private fun define(
        h: EmbosspatHost,
        rows: Int,
        cols: Int,
        gap: Int,
        frameWidth: Int,
        frameHeight: Int,
        nowMs: Long = 0L,
    ) {
        h.dispatch(PatternEvent.Define(rows = rows, cols = cols, gap = gap, frameWidth = frameWidth, frameHeight = frameHeight, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero result`() {
        val h = host()
        assertEquals(0, h.state.cellWidth)
        assertEquals(0, h.state.cellHeight)
        assertEquals(0, h.state.totalCells)
        assertFalse(h.state.needCrop)
        assertEquals(0, h.state.cropExcess)
        assertEquals(PatternStage.Empty, h.stage)
    }

    @Test
    fun `two by two zero gap fills frame without crop`() {
        val h = host()
        define(h, 2, 2, 0, 100, 100)
        assertEquals(50, h.state.cellWidth)
        assertEquals(50, h.state.cellHeight)
        assertEquals(4, h.state.totalCells)
        assertFalse(h.state.needCrop)
        assertEquals(0, h.state.cropExcess)
        assertEquals(PatternMark.FIT, h.lastMark)
    }

    @Test
    fun `gap ten shrinks cell width to forty five`() {
        val h = host()
        define(h, 2, 2, 10, 100, 100)
        assertEquals(45, h.state.cellWidth)
        assertEquals(45, h.state.cellHeight)
        assertTrue(h.state.needCrop)
    }

    @Test
    fun `three by three with gap five leaves thirty unit`() {
        val h = host()
        define(h, 3, 3, 5, 100, 100)
        assertEquals(30, h.state.cellWidth)
        assertEquals(30, h.state.cellHeight)
        assertEquals(9, h.state.totalCells)
    }

    @Test
    fun `single unit takes whole frame`() {
        val h = host()
        define(h, 1, 1, 0, 100, 100)
        assertEquals(100, h.state.cellWidth)
        assertEquals(100, h.state.cellHeight)
        assertEquals(1, h.state.totalCells)
        assertFalse(h.state.needCrop)
        assertEquals(0, h.state.cropExcess)
    }

    @Test
    fun `tiny cell below minimum triggers crop`() {
        val h = host()
        define(h, 1, 4, 0, 20, 20)
        assertEquals(5, h.state.cellWidth)
        assertTrue(h.state.needCrop)
        assertEquals(PatternMark.CROP, h.lastMark)
    }

    @Test
    fun `crop excess counts cells beyond capacity`() {
        val h = host()
        define(h, 2, 2, 10, 100, 100)
        assertEquals(3, h.state.cropExcess)
    }

    @Test
    fun `oversized gap clamps to half short side and degrades`() {
        val h = host()
        define(h, 2, 2, 80, 100, 100)
        assertEquals(25, h.state.cellWidth)
        assertEquals(PatternMark.GAP_CLAMP, h.lastMark)
        assertEquals(PatternStage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `zero rows fails`() {
        val h = host()
        define(h, 0, 2, 0, 100, 100)
        assertEquals(PatternStage.Failed, h.stage)
        assertEquals(PatternMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative cols fails`() {
        val h = host()
        define(h, 2, -1, 0, 100, 100)
        assertEquals(PatternStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative gap fails`() {
        val h = host()
        define(h, 2, 2, -4, 100, 100)
        assertEquals(PatternStage.Failed, h.stage)
        assertEquals(PatternMark.INVALID, h.lastMark)
    }

    @Test
    fun `zero frame width fails`() {
        val h = host()
        define(h, 2, 2, 0, 0, 100)
        assertEquals(PatternStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `negative frame height fails`() {
        val h = host()
        define(h, 2, 2, 0, 100, -3)
        assertEquals(PatternStage.Failed, h.stage)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        define(h, 3, 3, 5, 100, 100)
        h.dispatch(PatternEvent.Reset)
        assertEquals(0, h.state.cellWidth)
        assertEquals(0, h.state.totalCells)
        assertEquals(PatternStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        define(h, 2, 2, 0, 100, 100)
        define(h, 1, 4, 0, 20, 20)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["fitCount"])
        assertEquals(1, snap["cropCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `density scales cells over frame area`() {
        val h = host()
        define(h, 2, 2, 0, 100, 100)
        assertEquals(4, h.state.density)
    }

    @Test
    fun `event timestamp recorded from input`() {
        val h = host()
        define(h, 2, 2, 0, 100, 100, nowMs = 1700000000456L)
        assertEquals(1700000000456L, h.lastEventMs)
    }

    // 对账 · 复位只清排布面孔，事件总数与合身计数保留。
    @Test
    fun `reset keeps accumulated fit stats`() {
        val h = host()
        define(h, 2, 2, 0, 100, 100)
        h.dispatch(PatternEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.fitCount)
    }

    // 对账 · 单件占满版心时密度回到每单位面积一份。
    @Test
    fun `single unit density equals one`() {
        val h = host()
        define(h, 1, 1, 0, 100, 100)
        assertEquals(1, h.state.density)
    }
}
