package io.legado.app.core.host.gridcell

import io.legado.app.core.host.gridcell.GridcellEvent
import io.legado.app.core.host.gridcell.GridcellHost
import io.legado.app.core.host.gridcell.GridcellMark
import io.legado.app.core.host.gridcell.GridcellStage
import io.legado.app.core.host.gridcell.GridcellStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 方格版心状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GridcellHostTest {

    @Test
    fun `fresh host is empty with zero snapshot`() {
        val h = GridcellHost()
        assertEquals(GridcellStage.Empty, h.stage)
        assertEquals(0, h.state.cols)
        assertEquals(0, h.state.rows)
        assertTrue(h.state.balanced)
        assertEquals(0, h.state.imbalance)
    }

    @Test
    fun `even division yields zero margins and balanced ready`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(9, 9))
        h.dispatch(GridcellEvent.SetSide(3))
        assertEquals(GridcellStage.Ready, h.stage)
        assertEquals(3, h.state.cols)
        assertEquals(3, h.state.rows)
        assertEquals(0, h.state.left)
        assertEquals(0, h.state.right)
        assertEquals(0, h.state.top)
        assertEquals(0, h.state.bottom)
        assertTrue(h.state.balanced)
        assertEquals(0, h.state.imbalance)
    }

    @Test
    fun `integer division floors leftover onto margins`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(10, 10))
        h.dispatch(GridcellEvent.SetSide(3))
        assertEquals(3, h.state.cols)
        assertEquals(3, h.state.rows)
        assertEquals(1, 10 - h.state.cols * 3)
    }

    @Test
    fun `horizontal leftover splits left and right`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(7, 6))
        h.dispatch(GridcellEvent.SetSide(3))
        assertEquals(2, h.state.cols)
        assertEquals(0, h.state.left)
        assertEquals(1, h.state.right)
        assertTrue(h.state.balanced)
    }

    @Test
    fun `vertical leftover splits top and bottom`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(6, 7))
        h.dispatch(GridcellEvent.SetSide(3))
        assertEquals(2, h.state.rows)
        assertEquals(0, h.state.top)
        assertEquals(1, h.state.bottom)
    }

    @Test
    fun `axis leftover gap over one degrades with exact imbalance`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(9, 5))
        h.dispatch(GridcellEvent.SetSide(3))
        assertEquals(GridcellStage.Degraded, h.stage)
        assertFalse(h.state.balanced)
        assertEquals(2, h.state.imbalance)
        assertEquals(GridcellMark.IMBALANCED, h.lastMark)
    }

    @Test
    fun `width zero enters failed`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(0, 8))
        assertEquals(GridcellStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(GridcellMark.REJECTED, h.lastMark)
    }

    @Test
    fun `height zero enters failed`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(8, 0))
        assertEquals(GridcellStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `side zero hits divide guard and fails`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(8, 8))
        h.dispatch(GridcellEvent.SetSide(0))
        assertEquals(GridcellStage.Failed, h.stage)
        assertEquals(GridcellHost.REASON_SIDE_ILLEGAL, h.reason)
    }

    @Test
    fun `negative width enters failed`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(-4, 8))
        assertEquals(GridcellStage.Failed, h.stage)
        assertEquals(GridcellHost.REASON_WIDTH_ILLEGAL, h.reason)
    }

    @Test
    fun `side before page stays empty until page arrives`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetSide(3))
        assertEquals(GridcellStage.Empty, h.stage)
        assertEquals(0, h.state.cols)
        h.dispatch(GridcellEvent.SetPage(9, 9))
        assertEquals(GridcellStage.Ready, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(9, 9))
        h.dispatch(GridcellEvent.SetSide(3))
        h.dispatch(GridcellEvent.Reset)
        assertEquals(GridcellStage.Empty, h.stage)
        assertEquals(0, h.state.cols)
        assertTrue(h.stats.eventTotal > 0)
        // SetPage、SetSide 各计一次 successCount（Host.kt:103、:118）→ 2
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `events after failed are rejected and counted`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(0, 8))
        h.dispatch(GridcellEvent.SetSide(3))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GridcellMark.REJECTED, h.lastMark)
    }

    @Test
    fun `ready balanced event increments balanced counter`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(6, 6))
        h.dispatch(GridcellEvent.SetSide(3))
        assertEquals(1, h.stats.balancedCount)
        assertEquals(0, h.stats.imbalancedCount)
    }

    @Test
    fun `imbalanced event increments imbalanced counter`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(9, 5))
        h.dispatch(GridcellEvent.SetSide(3))
        assertEquals(1, h.stats.imbalancedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(6, 6))
        h.dispatch(GridcellEvent.SetSide(3))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["balancedCount"])
        val emptySnap = GridcellStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `spec view echoes current inputs`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(12, 15))
        h.dispatch(GridcellEvent.SetSide(4))
        val spec = h.spec()
        assertEquals(12, spec.width)
        assertEquals(15, spec.height)
        assertEquals(4, spec.side)
    }

    // 边界 · 最大偏斜恰为 1 仍判均衡。
    @Test
    fun `imbalance exactly one stays balanced`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(7, 7))
        h.dispatch(GridcellEvent.SetSide(3))
        assertEquals(1, h.state.imbalance)
        assertTrue(h.state.balanced)
        assertEquals(GridcellStage.Ready, h.stage)
    }

    // 边界 · 纵向余边为三时上下均分一与二。
    @Test
    fun `vertical leftover three splits one and two`() {
        val h = GridcellHost()
        h.dispatch(GridcellEvent.SetPage(8, 11))
        h.dispatch(GridcellEvent.SetSide(4))
        assertEquals(1, h.state.top)
        assertEquals(2, h.state.bottom)
    }
}
