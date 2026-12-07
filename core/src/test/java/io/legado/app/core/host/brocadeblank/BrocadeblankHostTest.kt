package io.legado.app.core.host.brocadeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锦地压印·空态收口纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BrocadeblankHostTest {

    private fun host() = BrocadeblankHost()

    private fun inspect(
        h: BrocadeblankHost,
        cellSide: Int,
        pageWidth: Int,
        pageHeight: Int,
        lineW: Int,
        nowMs: Long = 0L,
    ) {
        h.dispatch(BlankEvent.Inspect(cellSide, pageWidth, pageHeight, lineW, nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `all positive resolves ready`() {
        val h = host()
        inspect(h, 40, 100, 80, 4)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("brocadeblank-ready", h.state.messageKey)
        assertEquals("brocadeblank-advice-none", h.state.adviceKey)
        assertFalse(h.state.cellZero)
        assertFalse(h.state.pageInvalid)
        assertFalse(h.state.lineZero)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero cell side reports empty cell state`() {
        val h = host()
        inspect(h, 0, 100, 80, 4)
        assertFalse(h.state.resolved)
        assertTrue(h.state.cellZero)
        assertFalse(h.state.lineZero)
        assertEquals(BlankReason.CELL_ZERO, h.state.reason)
        assertEquals("brocadeblank-cell-zero", h.state.messageKey)
        assertEquals("brocadeblank-advice-set-cell", h.state.adviceKey)
        assertEquals(BlankMark.CELL_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.cellZeroCount)
    }

    @Test
    fun `zero line width reports empty line state`() {
        val h = host()
        inspect(h, 40, 100, 80, 0)
        assertFalse(h.state.resolved)
        assertTrue(h.state.lineZero)
        assertFalse(h.state.cellZero)
        assertEquals(BlankReason.LINE_ZERO, h.state.reason)
        assertEquals("brocadeblank-line-zero", h.state.messageKey)
        assertEquals("brocadeblank-advice-set-line", h.state.adviceKey)
        assertEquals(BlankMark.LINE_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.lineZeroCount)
    }

    @Test
    fun `zero page width reports invalid page failed`() {
        val h = host()
        inspect(h, 40, 0, 80, 4)
        assertFalse(h.state.resolved)
        assertTrue(h.state.pageInvalid)
        assertEquals(BlankReason.PAGE_INVALID, h.state.reason)
        assertEquals("brocadeblank-page-invalid", h.state.messageKey)
        assertEquals("brocadeblank-advice-set-page", h.state.adviceKey)
        assertEquals(BlankMark.PAGE_INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(2, h.reasonCode)
        assertEquals(1, h.stats.pageInvalidCount)
    }

    @Test
    fun `zero page height reports invalid page failed`() {
        val h = host()
        inspect(h, 40, 100, 0, 4)
        assertTrue(h.state.pageInvalid)
        assertEquals(BlankReason.PAGE_INVALID, h.state.reason)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.pageInvalidCount)
    }

    @Test
    fun `negative cell side fails invalid`() {
        val h = host()
        inspect(h, -1, 100, 80, 4)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("brocadeblank-invalid-input", h.lastHint)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative page width fails invalid`() {
        val h = host()
        inspect(h, 40, -1, 80, 4)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative line width fails invalid`() {
        val h = host()
        inspect(h, 40, 100, 80, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `page invalid advice key is stable`() {
        val h = host()
        inspect(h, 40, 0, 0, 4)
        assertEquals("brocadeblank-page-invalid", h.state.messageKey)
        assertEquals("brocadeblank-advice-set-page", h.state.adviceKey)
    }

    @Test
    fun `cell zero takes precedence over line zero`() {
        val h = host()
        inspect(h, 0, 100, 80, 0)
        assertEquals(BlankReason.CELL_ZERO, h.state.reason)
        assertTrue(h.state.cellZero)
        assertFalse(h.state.lineZero)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 40, 100, 80, 4)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals(0, h.state.cellSide)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals("", h.lastHint)
    }

    @Test
    fun `stats count ready empty invalid`() {
        val h = host()
        inspect(h, 40, 100, 80, 4)
        inspect(h, 0, 100, 80, 4)
        inspect(h, 40, 100, 80, 0)
        inspect(h, 40, 0, 80, 4)
        assertEquals(1, h.stats.readyCount)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(1, h.stats.pageInvalidCount)
        assertEquals(4, h.stats.eventTotal)
    }

    @Test
    fun `ready state carries no empty flags`() {
        val h = host()
        inspect(h, 40, 100, 80, 4)
        assertFalse(h.state.cellZero)
        assertFalse(h.state.pageInvalid)
        assertFalse(h.state.lineZero)
        assertEquals(0, h.stats.cellZeroCount)
        assertEquals(0, h.stats.lineZeroCount)
        assertEquals(0, h.stats.pageInvalidCount)
    }

    @Test
    fun `snapshot carries stable keys`() {
        val h = host()
        inspect(h, 40, 100, 80, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(7, snap.size)
    }
}
