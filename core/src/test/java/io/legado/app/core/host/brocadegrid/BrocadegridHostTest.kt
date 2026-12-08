package io.legado.app.core.host.brocadegrid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锦地压印·版心铺格纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BrocadegridHostTest {

    private fun host() = BrocadegridHost()

    private fun inspect(
        h: BrocadegridHost,
        pageWidth: Int,
        pageHeight: Int,
        cellW: Int,
        cellH: Int,
        nowMs: Long = 0L,
    ) {
        h.dispatch(GridEvent.Inspect(pageWidth, pageHeight, cellW, cellH, nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(GridReason.READY, h.state.reason)
        assertEquals(GridStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `exact fit resolves ready with full cells`() {
        val h = host()
        inspect(h, 100, 80, 20, 16)
        assertTrue(h.state.resolved)
        assertEquals(5, h.state.cols)
        assertEquals(5, h.state.rows)
        assertEquals(0, h.state.remW)
        assertEquals(0, h.state.remH)
        assertFalse(h.state.needPad)
        assertFalse(h.state.symmetricPad)
        assertFalse(h.state.wideRemainder)
        assertEquals(GridStage.Ready, h.stage)
    }

    @Test
    fun `vertical remainder only needs pad but not symmetric`() {
        val h = host()
        inspect(h, 100, 80, 20, 17)
        assertEquals(5, h.state.cols)
        assertEquals(4, h.state.rows)
        assertEquals(0, h.state.remW)
        assertEquals(12, h.state.remH)
        assertTrue(h.state.needPad)
        assertFalse(h.state.symmetricPad)
        // remH=12 > cellH/2=8，余边过半落 Degraded（BrocadegridHost:88/:114）
        assertEquals(GridStage.Degraded, h.stage)
    }

    @Test
    fun `both remainders trigger symmetric pad`() {
        val h = host()
        inspect(h, 101, 81, 20, 16)
        assertEquals(5, h.state.cols)
        assertEquals(5, h.state.rows)
        assertEquals(1, h.state.remW)
        assertEquals(1, h.state.remH)
        assertTrue(h.state.needPad)
        assertTrue(h.state.symmetricPad)
        assertEquals(GridStage.Ready, h.stage)
    }

    @Test
    fun `remainder over half cell degrades`() {
        val h = host()
        inspect(h, 100, 89, 20, 16)
        assertEquals(5, h.state.cols)
        assertEquals(5, h.state.rows)
        assertEquals(9, h.state.remH)
        assertTrue(h.state.wideRemainder)
        assertFalse(h.state.resolved)
        assertEquals(GridReason.WIDE_REMAINDER, h.state.reason)
        assertEquals("brocadegrid-wide-remainder", h.state.messageKey)
        assertEquals("brocadegrid-advice-adjust-cell", h.state.adviceKey)
        assertEquals(GridMark.WIDE_REMAINDER, h.lastMark)
        assertEquals(GridStage.Degraded, h.stage)
    }

    @Test
    fun `remainder exactly half cell is not wide`() {
        val h = host()
        inspect(h, 100, 40, 20, 16)
        assertEquals(2, h.state.rows)
        assertEquals(8, h.state.remH)
        assertFalse(h.state.wideRemainder)
        assertTrue(h.state.needPad)
        assertEquals(GridStage.Ready, h.stage)
    }

    @Test
    fun `zero page width reports empty page`() {
        val h = host()
        inspect(h, 0, 80, 20, 16)
        assertFalse(h.state.resolved)
        assertEquals(GridReason.EMPTY_PAGE, h.state.reason)
        assertEquals("brocadegrid-empty-page", h.state.messageKey)
        assertEquals("brocadegrid-advice-set-page", h.state.adviceKey)
        assertEquals(GridMark.EMPTY_PAGE, h.lastMark)
        assertEquals(GridStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero page height reports empty page`() {
        val h = host()
        inspect(h, 100, 0, 20, 16)
        assertEquals(GridReason.EMPTY_PAGE, h.state.reason)
        assertEquals(GridStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative page width fails`() {
        val h = host()
        inspect(h, -1, 80, 20, 16)
        assertEquals(GridMark.INVALID, h.lastMark)
        assertEquals("brocadegrid-invalid-input", h.lastHint)
        assertEquals(GridStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative page height fails`() {
        val h = host()
        inspect(h, 100, -1, 20, 16)
        assertEquals(GridStage.Failed, h.stage)
        assertEquals(GridMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative cell width fails`() {
        val h = host()
        inspect(h, 100, 80, -1, 16)
        assertEquals(GridStage.Failed, h.stage)
        assertEquals(GridMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero cell width fails with cell zero code`() {
        val h = host()
        inspect(h, 100, 80, 0, 16)
        assertEquals(GridStage.Failed, h.stage)
        assertEquals(GridMark.INVALID, h.lastMark)
        assertEquals("brocadegrid-cell-zero", h.lastHint)
        assertEquals(2, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero cell height fails`() {
        val h = host()
        inspect(h, 100, 80, 20, 0)
        assertEquals(GridStage.Failed, h.stage)
        assertEquals(2, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 100, 80, 20, 16)
        h.dispatch(GridEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals(0, h.state.cols)
        assertEquals(GridStage.Empty, h.stage)
        assertEquals(GridMark.READY, h.lastMark)
        assertEquals("", h.lastHint)
    }

    @Test
    fun `stats count ready and pad sessions`() {
        val h = host()
        inspect(h, 100, 80, 20, 16)
        inspect(h, 101, 81, 20, 16)
        assertEquals(2, h.stats.readyCount)
        assertEquals(1, h.stats.padCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `ready advice differs by pad need`() {
        val h = host()
        inspect(h, 100, 80, 20, 16)
        assertEquals("brocadegrid-ready", h.state.messageKey)
        assertEquals("brocadegrid-advice-none", h.state.adviceKey)
        inspect(h, 101, 81, 20, 16)
        assertEquals("brocadegrid-advice-pad-edge", h.state.adviceKey)
    }

    @Test
    fun `snapshot carries stable keys`() {
        val h = host()
        inspect(h, 100, 80, 20, 16)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["padCount"])
        assertEquals(7, snap.size)
    }
}
