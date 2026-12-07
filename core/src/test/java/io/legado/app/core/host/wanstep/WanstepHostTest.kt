package io.legado.app.core.host.wanstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 万字单元铺排纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class WanstepHostTest {

    private fun host() = WanstepHost()

    private fun inspect(h: WanstepHost, cells: Int, side: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(cells = cells, side = side, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `square count fills grid ready with total width height`() {
        val h = host()
        inspect(h, 4, 20)
        assertTrue(h.state.resolved)
        assertEquals(2, h.state.cols)
        assertEquals(2, h.state.rows)
        assertEquals(40, h.state.totalWidth)
        assertEquals(40, h.state.totalHeight)
        assertFalse(h.state.needOffset)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals("wanstep-ready", h.state.messageKey)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `five cells wrap three columns two rows and ask offset`() {
        val h = host()
        inspect(h, 5, 20)
        assertFalse(h.state.resolved)
        assertEquals(3, h.state.cols)
        assertEquals(2, h.state.rows)
        assertEquals(60, h.state.totalWidth)
        assertEquals(40, h.state.totalHeight)
        assertTrue(h.state.needOffset)
        assertEquals(StepReason.ROW_INCOMPLETE, h.state.reason)
        assertEquals("wanstep-row-incomplete", h.state.messageKey)
        assertEquals("wanstep-advice-offset-edge", h.state.adviceKey)
        assertEquals(StepMark.ROW_INCOMPLETE, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `single cell forms one by one grid`() {
        val h = host()
        inspect(h, 1, 20)
        assertEquals(1, h.state.cols)
        assertEquals(1, h.state.rows)
        assertEquals(20, h.state.totalWidth)
        assertEquals(20, h.state.totalHeight)
        assertFalse(h.state.needOffset)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `nine cells fill three by three square`() {
        val h = host()
        inspect(h, 9, 20)
        assertEquals(3, h.state.cols)
        assertEquals(3, h.state.rows)
        assertEquals(60, h.state.totalWidth)
        assertEquals(60, h.state.totalHeight)
        assertFalse(h.state.needOffset)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `seven cells leave one short last row`() {
        val h = host()
        inspect(h, 7, 20)
        assertEquals(3, h.state.cols)
        assertEquals(3, h.state.rows)
        assertTrue(h.state.needOffset)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `six cells complete two rows of three`() {
        val h = host()
        inspect(h, 6, 20)
        assertEquals(3, h.state.cols)
        assertEquals(2, h.state.rows)
        assertFalse(h.state.needOffset)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `three cells wrap two columns two rows offset`() {
        val h = host()
        inspect(h, 3, 20)
        assertEquals(2, h.state.cols)
        assertEquals(2, h.state.rows)
        assertTrue(h.state.needOffset)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `zero cells reports empty key`() {
        val h = host()
        inspect(h, 0, 20)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.CELL_ZERO, h.state.reason)
        assertEquals("wanstep-cell-zero", h.state.messageKey)
        assertEquals("wanstep-advice-add-cells", h.state.adviceKey)
        assertEquals(0, h.state.cols)
        assertEquals(0, h.state.rows)
        assertEquals(StepMark.CELL_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `zero side reports empty key`() {
        val h = host()
        inspect(h, 5, 0)
        assertEquals(StepReason.SIDE_ZERO, h.state.reason)
        assertEquals("wanstep-side-zero", h.state.messageKey)
        assertEquals("wanstep-advice-set-side", h.state.adviceKey)
        assertEquals(0, h.state.totalWidth)
        assertEquals(0, h.state.totalHeight)
        assertEquals(StepMark.SIDE_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `negative cells fails with invalid code`() {
        val h = host()
        inspect(h, -1, 20)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("wanstep-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative side fails`() {
        val h = host()
        inspect(h, 5, -1)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 4, 20)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 4, 20)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["offsetCount"])
    }

    @Test
    fun `degraded and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 5, 20)
        inspect(h, 0, 20)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.offsetCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 4, 20)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.cells)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 4, 20)
        inspect(h, 5, 20)
        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
