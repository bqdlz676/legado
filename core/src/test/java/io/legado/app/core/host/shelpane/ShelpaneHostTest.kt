package io.legado.app.core.host.shelpane

import io.legado.app.core.host.shelpane.PaneMark
import io.legado.app.core.host.shelpane.PaneStage
import io.legado.app.core.host.shelpane.ShelfpaneEvent
import io.legado.app.core.host.shelpane.ShelfpaneHost
import io.legado.app.core.host.shelpane.ShelfpaneStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架分栏单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfpaneHostTest {

    private fun host() = ShelfpaneHost()

    @Test
    fun `initial state empty`() {
        val h = host()
        assertEquals(0, h.state.cells.size)
        assertEquals(0, h.state.capacity)
        assertEquals(PaneStage.Empty, h.stage)
    }

    @Test
    fun `data ready nine books three columns`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 9, gap = 12, padding = 16, hintColumns = 3))
        assertEquals(3, h.state.columns)
        assertEquals(3, h.state.rows)
        assertEquals(9, h.state.capacity)
        assertEquals(9, h.state.cells.size)
        assertEquals(PaneStage.Ready, h.stage)
    }

    @Test
    fun `cell index maps to row and col`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 9, gap = 12, padding = 16, hintColumns = 3))
        val mid = h.state.cells.first { it.index == 4 }
        assertEquals(1, mid.row)
        assertEquals(1, mid.col)
        val last = h.state.cells.first { it.index == 8 }
        assertEquals(2, last.row)
        assertEquals(2, last.col)
    }

    @Test
    fun `hint columns above max clamped to eight`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 4, gap = 12, padding = 16, hintColumns = 20))
        assertEquals(8, h.state.columns)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(PaneMark.CLAMPED, h.lastMark)
        assertEquals(PaneStage.Degraded, h.stage)
    }

    @Test
    fun `hint columns below min clamped to one`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 4, gap = 12, padding = 16, hintColumns = 0))
        assertEquals(1, h.state.columns)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `narrow width derives single column`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = 200, count = 3, gap = 8, padding = 0, hintColumns = 0))
        assertEquals(1, h.state.columns)
        assertEquals(3, h.state.rows)
    }

    @Test
    fun `count exact multiple rows exact`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 6, gap = 12, padding = 16, hintColumns = 3))
        assertEquals(2, h.state.rows)
        assertEquals(6, h.state.capacity)
    }

    @Test
    fun `count remainder adds partial row`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 7, gap = 12, padding = 16, hintColumns = 3))
        assertEquals(3, h.state.rows)
        assertEquals(9, h.state.capacity)
        assertEquals(7, h.state.cells.size)
    }

    @Test
    fun `zero count stays empty`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 0, gap = 12, padding = 16, hintColumns = 3))
        assertEquals(0, h.state.rows)
        assertEquals(0, h.state.capacity)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(PaneMark.EMPTY_INPUT, h.lastMark)
        assertEquals(PaneStage.Empty, h.stage)
    }

    @Test
    fun `negative width invalid failed`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = -1, count = 4, gap = 12, padding = 16, hintColumns = 3))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(PaneMark.INVALID, h.lastMark)
        assertEquals(PaneStage.Failed, h.stage)
    }

    @Test
    fun `negative gap invalid failed`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 4, gap = -2, padding = 16, hintColumns = 3))
        assertEquals(PaneStage.Failed, h.stage)
    }

    @Test
    fun `negative count invalid failed`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = -5, gap = 12, padding = 16, hintColumns = 3))
        assertEquals(PaneMark.INVALID, h.lastMark)
        assertEquals(PaneStage.Failed, h.stage)
    }

    @Test
    fun `set columns reflows existing cells`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 6, gap = 12, padding = 16, hintColumns = 3))
        h.dispatch(ShelfpaneEvent.SetColumns(2))
        assertEquals(2, h.state.columns)
        assertEquals(3, h.state.rows)
        assertEquals(6, h.state.capacity)
        assertEquals(6, h.state.cells.size)
    }

    @Test
    fun `reset restores empty layout`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 6, gap = 12, padding = 16, hintColumns = 3))
        h.dispatch(ShelfpaneEvent.Reset)
        assertEquals(0, h.state.cells.size)
        assertEquals(PaneStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot and empty stats`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 3, gap = 12, padding = 16, hintColumns = 3))
        val snap = h.stats.snapshot()
        assertEquals(4, snap.size)
        assertEquals(1, snap["eventTotal"])
        val empty = ShelfpaneStats.Empty
        assertEquals(0, empty.eventTotal)
        assertTrue(empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `reset retains accumulated empty clamped event counters`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 0, gap = 12, padding = 16, hintColumns = 3))
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 4, gap = 12, padding = 16, hintColumns = 20))
        h.dispatch(ShelfpaneEvent.Reset)
        assertEquals(PaneStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `failed stage sticky after later valid load`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = -1, count = 4, gap = 12, padding = 16, hintColumns = 3))
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 9, gap = 12, padding = 16, hintColumns = 3))
        assertEquals(PaneStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(9, h.state.cells.size)
    }

    @Test
    fun `set columns on empty layout clamps and stays empty`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.SetColumns(20))
        assertEquals(PaneStage.Empty, h.stage)
        assertEquals(8, h.state.columns)
        assertEquals(0, h.state.cells.size)
    }

    @Test
    fun `mixed batch tally matches dispatched events`() {
        val h = host()
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 0, gap = 12, padding = 16, hintColumns = 3))
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 4, gap = 12, padding = 16, hintColumns = 20))
        h.dispatch(ShelfpaneEvent.DataReady(width = 1080, count = 9, gap = 12, padding = 16, hintColumns = 3))
        assertEquals(3, h.stats.eventTotal)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.clampedCount)
    }
}
