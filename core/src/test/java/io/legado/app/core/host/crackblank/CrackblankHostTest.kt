package io.legado.app.core.host.crackblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 冰裂纹空态单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CrackblankHostTest {

    @Test
    fun `fresh host starts empty with blank copy`() {
        val h = CrackblankHost()
        assertEquals(CrackblankStage.Empty, h.stage)
        assertEquals("", h.state.textKey)
        assertEquals("", h.state.suggestion)
        assertEquals(0, h.state.hintValue)
    }

    @Test
    fun `main zero blank maps to main copy key`() {
        val h = CrackblankHost()
        h.dispatch(CrackblankEvent.ShowBlank(0, 0, 1000L))
        assertEquals(CrackblankStage.Ready, h.stage)
        assertEquals("icecrack.blank.main_zero", h.state.textKey)
        assertEquals("重印主裂：沿坯面压出一条主裂纹", h.state.suggestion)
        assertEquals(0, h.state.hintValue)
        assertEquals(1, h.stats.renderedCount)
        assertEquals(CrackblankMark.PLAIN, h.lastMark)
    }

    @Test
    fun `invalid fork blank maps to fork copy key`() {
        val h = CrackblankHost()
        h.dispatch(CrackblankEvent.ShowBlank(1, 181, 1000L))
        assertEquals("icecrack.blank.fork_invalid", h.state.textKey)
        assertEquals("校正分叉：角度须落在 0 至 180 度", h.state.suggestion)
        assertEquals(181, h.state.hintValue)
    }

    @Test
    fun `line zero blank maps to line copy key`() {
        val h = CrackblankHost()
        h.dispatch(CrackblankEvent.ShowBlank(2, 0, 1000L))
        assertEquals("icecrack.blank.line_zero", h.state.textKey)
        assertEquals("回退线宽：描绘线宽不得为零", h.state.suggestion)
    }

    @Test
    fun `negative hint value degrades but keeps copy`() {
        val h = CrackblankHost()
        h.dispatch(CrackblankEvent.ShowBlank(0, -3, 1000L))
        assertEquals(CrackblankStage.Degraded, h.stage)
        assertEquals("icecrack.blank.main_zero", h.state.textKey)
        assertEquals(-3, h.state.hintValue)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(CrackblankMark.DEGRADED, h.lastMark)
    }

    @Test
    fun `negative kind enters failed`() {
        val h = CrackblankHost()
        h.dispatch(CrackblankEvent.ShowBlank(-1, 0, 1000L))
        assertEquals(CrackblankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.failedCount)
        assertEquals(CrackblankMark.INVALID, h.lastMark)
    }

    @Test
    fun `kind over two enters failed`() {
        val h = CrackblankHost()
        h.dispatch(CrackblankEvent.ShowBlank(3, 0, 1000L))
        assertEquals(CrackblankStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `later events after failed are rejected`() {
        val h = CrackblankHost()
        h.dispatch(CrackblankEvent.ShowBlank(3, 0, 1000L))
        h.dispatch(CrackblankEvent.ShowBlank(0, 0, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(CrackblankMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same blank is idempotent`() {
        val h = CrackblankHost()
        h.dispatch(CrackblankEvent.ShowBlank(1, 181, 1000L))
        h.dispatch(CrackblankEvent.ShowBlank(1, 181, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(CrackblankMark.IDEMPOTENT, h.lastMark)
        assertEquals(181, h.state.hintValue)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = CrackblankHost()
        h.dispatch(CrackblankEvent.ShowBlank(0, 0, 1000L))
        h.dispatch(CrackblankEvent.Reset)
        assertEquals(CrackblankStage.Empty, h.stage)
        assertEquals("", h.state.textKey)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(CrackblankMark.RESET, h.lastMark)
    }

    @Test
    fun `fork blank echoes bad angle as hint`() {
        val h = CrackblankHost()
        h.dispatch(CrackblankEvent.ShowBlank(1, 240, 1000L))
        assertEquals(CrackblankStage.Ready, h.stage)
        assertEquals(240, h.state.hintValue)
        assertEquals("icecrack.blank.fork_invalid", h.state.textKey)
    }

    @Test
    fun `line zero blank with zero weight stays ready`() {
        val h = CrackblankHost()
        h.dispatch(CrackblankEvent.ShowBlank(2, 0, 1000L))
        assertEquals(CrackblankStage.Ready, h.stage)
        assertEquals(0, h.state.hintValue)
        assertEquals(1, h.stats.renderedCount)
    }

    @Test
    fun `three valid blanks render three times`() {
        val h = CrackblankHost()
        h.dispatch(CrackblankEvent.ShowBlank(0, 0, 1000L))
        h.dispatch(CrackblankEvent.ShowBlank(1, 181, 1001L))
        h.dispatch(CrackblankEvent.ShowBlank(2, 0, 1002L))
        assertEquals(3, h.stats.renderedCount)
        assertEquals(0, h.stats.degradedCount)
    }

    @Test
    fun `large negative hint keeps main suggestion`() {
        val h = CrackblankHost()
        h.dispatch(CrackblankEvent.ShowBlank(0, -100, 1000L))
        assertEquals("重印主裂：沿坯面压出一条主裂纹", h.state.suggestion)
        assertEquals(-100, h.state.hintValue)
        assertEquals(CrackblankStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = CrackblankHost()
        h.dispatch(CrackblankEvent.ShowBlank(0, 0, 1000L))
        h.dispatch(CrackblankEvent.ShowBlank(1, -5, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["renderedCount"])
        assertEquals(1, snap["degradedCount"])
        val emptySnap = CrackblankStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
