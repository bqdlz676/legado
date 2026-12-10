package io.legado.app.core.host.windowlattice

import io.legado.app.core.host.windowlattice.LatticeCell
import io.legado.app.core.host.windowlattice.LatticeMark
import io.legado.app.core.host.windowlattice.LatticeStage
import io.legado.app.core.host.windowlattice.WindowLatticeEvent
import io.legado.app.core.host.windowlattice.WindowLatticeHost
import io.legado.app.core.host.windowlattice.WindowLatticeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 冰裂纹窗棂状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class WindowLatticeHostTest {

    private fun hostWithGrid(rows: Int = 4, cols: Int = 4): WindowLatticeHost {
        val h = WindowLatticeHost()
        h.dispatch(WindowLatticeEvent.Resize(rows, cols))
        return h
    }

    @Test
    fun `fresh host starts empty with no grid`() {
        val h = WindowLatticeHost()
        assertEquals(LatticeStage.Empty, h.stage)
        assertEquals(0, h.state.rows)
        assertEquals(0, h.state.cols)
        assertTrue(h.state.cells.isEmpty())
    }

    @Test
    fun `clean resize lays grid and lands ready`() {
        val h = hostWithGrid(4, 4)
        assertEquals(LatticeStage.Ready, h.stage)
        assertEquals(4, h.state.rows)
        assertEquals(4, h.state.cols)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `grid dimensions clamp to two twelve range both sides`() {
        val h = hostWithGrid(1, 20)
        assertEquals(2, h.state.rows)
        assertEquals(12, h.state.cols)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(LatticeStage.Degraded, h.stage)
    }

    @Test
    fun `oversized product trims proportionally and counts trimmed`() {
        val h = hostWithGrid(20, 20)
        assertTrue(h.state.rows in 2..12)
        assertTrue(h.state.cols in 2..12)
        assertTrue(h.state.rows * h.state.cols <= 144)
        assertEquals(1, h.stats.trimmedCount)
        assertEquals(LatticeMark.TRIMMED, h.lastMark)
    }

    @Test
    fun `in bounds cells are kept on data ready`() {
        val h = hostWithGrid(4, 4)
        h.dispatch(WindowLatticeEvent.DataReady(
            listOf(LatticeCell(0, 0, 1), LatticeCell(3, 3, 2))
        ))
        assertEquals(2, h.state.cells.size)
        assertEquals(LatticeStage.Ready, h.stage)
    }

    @Test
    fun `out of bounds cells are dropped and counted`() {
        val h = hostWithGrid(4, 4)
        h.dispatch(WindowLatticeEvent.DataReady(
            listOf(LatticeCell(-1, 0, 1), LatticeCell(4, 3, 1), LatticeCell(2, 2, 1))
        ))
        assertEquals(1, h.state.cells.size)
        assertEquals(2, h.stats.droppedCount)
        assertEquals(LatticeMark.DROPPED, h.lastMark)
        assertEquals(LatticeStage.Degraded, h.stage)
    }

    @Test
    fun `duplicate coordinate keeps first arrival and counts deduped`() {
        val h = hostWithGrid(4, 4)
        h.dispatch(WindowLatticeEvent.DataReady(
            listOf(LatticeCell(1, 1, 1), LatticeCell(1, 1, 3))
        ))
        assertEquals(1, h.state.cells.size)
        assertEquals(1, h.state.cells[0].span)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(LatticeMark.DEDUPED, h.lastMark)
    }

    @Test
    fun `toggle adds absent cell`() {
        val h = hostWithGrid(4, 4)
        h.dispatch(WindowLatticeEvent.ToggleCell(2, 3))
        assertEquals(1, h.state.cells.size)
        assertEquals(2, h.state.cells[0].row)
        assertEquals(3, h.state.cells[0].col)
    }

    @Test
    fun `toggle removes present cell`() {
        val h = hostWithGrid(4, 4)
        h.dispatch(WindowLatticeEvent.ToggleCell(2, 3))
        h.dispatch(WindowLatticeEvent.ToggleCell(2, 3))
        assertTrue(h.state.cells.isEmpty())
    }

    @Test
    fun `toggle outside grid is rejected and counted`() {
        val h = hostWithGrid(4, 4)
        h.dispatch(WindowLatticeEvent.ToggleCell(5, 1))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(LatticeMark.REJECTED, h.lastMark)
        assertTrue(h.state.cells.isEmpty())
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithGrid(6, 6)
        h.dispatch(WindowLatticeEvent.ToggleCell(1, 1))
        h.dispatch(WindowLatticeEvent.Reset)
        assertEquals(LatticeStage.Empty, h.stage)
        assertEquals(0, h.state.rows)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `shrinking resize drops cells outside new bounds`() {
        val h = hostWithGrid(6, 6)
        h.dispatch(WindowLatticeEvent.DataReady(listOf(LatticeCell(1, 1, 1), LatticeCell(5, 5, 1))))
        h.dispatch(WindowLatticeEvent.Resize(3, 3))
        assertEquals(1, h.state.cells.size)
        assertEquals(1, h.stats.droppedCount)
    }

    @Test
    fun `data ready before resize drops everything and stays empty`() {
        val h = WindowLatticeHost()
        h.dispatch(WindowLatticeEvent.DataReady(listOf(LatticeCell(0, 0, 1))))
        assertEquals(LatticeStage.Empty, h.stage)
        assertEquals(1, h.stats.droppedCount)
        assertTrue(h.state.cells.isEmpty())
    }

    @Test
    fun `square grid at twelve by twelve stays without trim`() {
        val h = hostWithGrid(12, 12)
        assertEquals(0, h.stats.trimmedCount)
        assertEquals(12, h.state.rows)
        assertEquals(12, h.state.cols)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithGrid(1, 20)
        h.dispatch(WindowLatticeEvent.ToggleCell(9, 9))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = WindowLatticeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：行列恰为下限 2 等号，不触发钳制，铺格就绪。
    @Test
    fun `grid lower bound equal dimensions ready`() {
        val h = hostWithGrid(2, 2)
        assertEquals(LatticeStage.Ready, h.stage)
        assertEquals(2, h.state.rows)
        assertEquals(2, h.state.cols)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：末行末列坐标 (rows-1, cols-1) 等号落在界内，翻转被接受。
    @Test
    fun `last in bounds coordinate accepted equal`() {
        val h = hostWithGrid(4, 4)
        h.dispatch(WindowLatticeEvent.ToggleCell(3, 3))
        assertEquals(1, h.state.cells.size)
        assertEquals(LatticeMark.PLAIN, h.lastMark)
    }
}
