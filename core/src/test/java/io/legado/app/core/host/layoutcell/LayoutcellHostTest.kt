package io.legado.app.core.host.layoutcell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 栅格落位纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LayoutcellHostTest {

    private fun host() = LayoutcellHost()

    private fun define(h: LayoutcellHost) {
        h.dispatch(CellEvent.Define(lineHeight = 24, pageWidth = 300, nowMs = 0L))
    }

    @Test
    fun `initial state empty with zero counters`() {
        val h = host()
        assertEquals(0, h.state.rowCount)
        assertEquals(0, h.state.totalHeight)
        assertFalse(h.state.overflow)
        assertEquals(CellStage.Empty, h.stage)
    }

    @Test
    fun `define grid lands ready and configured`() {
        val h = host()
        define(h)
        assertTrue(h.state.configured)
        assertEquals(24, h.state.lineHeight)
        assertEquals(CellStage.Ready, h.stage)
    }

    @Test
    fun `first row sits at y zero with x range preserved`() {
        val h = host()
        define(h)
        h.dispatch(CellEvent.FeedRow(xStart = 12, xEnd = 120, nowMs = 1L))
        val row = h.state.rows[0]
        assertEquals(0, row.rowIndex)
        assertEquals(0, row.yTop)
        assertEquals(24, row.yBottom)
        assertEquals(12, row.xStart)
        assertEquals(120, row.xEnd)
        assertEquals(108, row.lineWidth)
    }

    @Test
    fun `second row y coordinates follow line height`() {
        val h = host()
        define(h)
        h.dispatch(CellEvent.FeedRow(xStart = 0, xEnd = 90, nowMs = 2L))
        h.dispatch(CellEvent.FeedRow(xStart = 4, xEnd = 96, nowMs = 3L))
        val second = h.state.rows[1]
        assertEquals(1, second.rowIndex)
        assertEquals(24, second.yTop)
        assertEquals(48, second.yBottom)
    }

    @Test
    fun `negative x start fails and counts invalid`() {
        val h = host()
        define(h)
        h.dispatch(CellEvent.FeedRow(xStart = -1, xEnd = 80, nowMs = 4L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(CellMark.INVALID, h.lastMark)
        assertEquals(CellStage.Failed, h.stage)
    }

    @Test
    fun `reversed x range fails`() {
        val h = host()
        define(h)
        h.dispatch(CellEvent.FeedRow(xStart = 90, xEnd = 30, nowMs = 5L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(CellStage.Failed, h.stage)
    }

    @Test
    fun `non positive line height fails`() {
        val h = host()
        h.dispatch(CellEvent.Define(lineHeight = 0, pageWidth = 300, nowMs = 6L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(CellStage.Failed, h.stage)
    }

    @Test
    fun `non positive page width fails`() {
        val h = host()
        h.dispatch(CellEvent.Define(lineHeight = 24, pageWidth = -1, nowMs = 7L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(CellStage.Failed, h.stage)
    }

    @Test
    fun `row beyond page width degrades and marks overflow`() {
        val h = host()
        define(h)
        h.dispatch(CellEvent.FeedRow(xStart = 0, xEnd = 320, nowMs = 8L))
        assertTrue(h.state.overflow)
        assertEquals(CellStage.Degraded, h.stage)
        assertEquals(CellMark.OVERFLOW, h.lastMark)
        assertEquals(1, h.stats.overflowCount)
    }

    @Test
    fun `feed before define stays off`() {
        val h = host()
        h.dispatch(CellEvent.FeedRow(xStart = 0, xEnd = 40, nowMs = 9L))
        assertEquals(CellMark.OFF, h.lastMark)
        assertEquals(CellStage.Empty, h.stage)
        assertEquals(0, h.stats.rowCount)
    }

    @Test
    fun `close with no rows marks empty`() {
        val h = host()
        define(h)
        h.dispatch(CellEvent.Close(nowMs = 10L))
        assertEquals(CellMark.EMPTY, h.lastMark)
        assertEquals(0, h.state.rowCount)
    }

    @Test
    fun `reset clears rows and restores empty`() {
        val h = host()
        define(h)
        h.dispatch(CellEvent.FeedRow(xStart = 0, xEnd = 60, nowMs = 11L))
        h.dispatch(CellEvent.Reset)
        assertEquals(0, h.state.rowCount)
        assertEquals(0, h.state.totalHeight)
        assertEquals(CellStage.Empty, h.stage)
    }

    @Test
    fun `total height equals row count times line height`() {
        val h = host()
        define(h)
        h.dispatch(CellEvent.FeedRow(xStart = 0, xEnd = 60, nowMs = 12L))
        h.dispatch(CellEvent.FeedRow(xStart = 0, xEnd = 70, nowMs = 13L))
        h.dispatch(CellEvent.FeedRow(xStart = 0, xEnd = 50, nowMs = 14L))
        assertEquals(3, h.state.rowCount)
        assertEquals(72, h.state.totalHeight)
    }

    @Test
    fun `max x tracks largest right endpoint`() {
        val h = host()
        define(h)
        h.dispatch(CellEvent.FeedRow(xStart = 0, xEnd = 60, nowMs = 15L))
        h.dispatch(CellEvent.FeedRow(xStart = 10, xEnd = 140, nowMs = 16L))
        h.dispatch(CellEvent.FeedRow(xStart = 0, xEnd = 90, nowMs = 17L))
        assertEquals(140, h.state.maxX)
    }

    @Test
    fun `equal start end row is blank width and kept`() {
        val h = host()
        define(h)
        h.dispatch(CellEvent.FeedRow(xStart = 30, xEnd = 30, nowMs = 18L))
        assertEquals(1, h.state.rowCount)
        assertEquals(0, h.state.rows[0].lineWidth)
        assertEquals(1, h.stats.blankWidthCount)
        assertEquals(CellStage.Ready, h.stage)
    }
}
