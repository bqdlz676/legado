package io.legado.app.core.host.wanblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 万字空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class WanblankHostTest {

    private fun host() = WanblankHost()

    private fun inspect(h: WanblankHost, cells: Int, stroke: Int, side: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(cells = cells, stroke = stroke, side = side, nowMs = nowMs))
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
    fun `all valid inputs resolve ready`() {
        val h = host()
        inspect(h, 4, 3, 20)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("wanblank-ready", h.state.messageKey)
        assertEquals("wanblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `zero cells reports cell zero key`() {
        val h = host()
        inspect(h, 0, 3, 20)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.CELL_ZERO, h.state.reason)
        assertEquals("wanblank-cell-zero", h.state.messageKey)
        assertEquals("wanblank-advice-add-cells", h.state.adviceKey)
        assertEquals(BlankMark.CELL_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `zero stroke reports stroke invalid key`() {
        val h = host()
        inspect(h, 4, 0, 20)
        assertEquals(BlankReason.STROKE_INVALID, h.state.reason)
        assertEquals("wanblank-stroke-invalid", h.state.messageKey)
        assertEquals("wanblank-advice-set-stroke", h.state.adviceKey)
        assertEquals(BlankMark.STROKE_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `negative stroke still reports stroke invalid`() {
        val h = host()
        inspect(h, 4, -1, 20)
        assertEquals(BlankReason.STROKE_INVALID, h.state.reason)
        assertEquals(BlankMark.STROKE_INVALID, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `zero side reports side zero key`() {
        val h = host()
        inspect(h, 4, 3, 0)
        assertEquals(BlankReason.SIDE_ZERO, h.state.reason)
        assertEquals("wanblank-side-zero", h.state.messageKey)
        assertEquals("wanblank-advice-set-side", h.state.adviceKey)
        assertEquals(BlankMark.SIDE_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `negative cells fails with invalid code`() {
        val h = host()
        inspect(h, -1, 3, 20)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals("wanblank-invalid-input", h.lastHint)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative side fails`() {
        val h = host()
        inspect(h, 4, 3, -1)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `cell zero beats stroke invalid and side zero`() {
        val h = host()
        inspect(h, 0, 0, 0)
        assertEquals(BlankReason.CELL_ZERO, h.state.reason)
        assertEquals(BlankMark.CELL_ZERO, h.lastMark)
    }

    @Test
    fun `stroke invalid beats side zero`() {
        val h = host()
        inspect(h, 1, 0, 0)
        assertEquals(BlankReason.STROKE_INVALID, h.state.reason)
        assertEquals(BlankMark.STROKE_INVALID, h.lastMark)
    }

    @Test
    fun `side zero wins when stroke positive`() {
        val h = host()
        inspect(h, 1, 2, 0)
        assertEquals(BlankReason.SIDE_ZERO, h.state.reason)
        assertEquals(BlankMark.SIDE_ZERO, h.lastMark)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 4, 3, 20)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total`() {
        val h = host()
        inspect(h, 4, 3, 20)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["cellZeroCount"])
        assertEquals(0, snap["strokeInvalidCount"])
        assertEquals(0, snap["sideZeroCount"])
    }

    @Test
    fun `empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 0, 3, 20)
        inspect(h, 4, 0, 20)
        inspect(h, 4, 3, 0)
        assertEquals(3, h.stats.emptyCount)
        assertEquals(1, h.stats.cellZeroCount)
        assertEquals(1, h.stats.strokeInvalidCount)
        assertEquals(1, h.stats.sideZeroCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 4, 3, 20)
        inspect(h, -3, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.cells)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `ready resolution echoes inputs`() {
        val h = host()
        inspect(h, 7, 2, 16)
        assertEquals(7, h.state.cells)
        assertEquals(2, h.state.stroke)
        assertEquals(16, h.state.side)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 4, 3, 20)
        inspect(h, 0, 3, 20)
        h.dispatch(BlankEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
