package io.legado.app.core.host.wmarkblank

import io.legado.app.core.host.wmarkblank.WmarkblankEvent
import io.legado.app.core.host.wmarkblank.WmarkblankHost
import io.legado.app.core.host.wmarkblank.WmarkblankMark
import io.legado.app.core.host.wmarkblank.WmarkblankStage
import io.legado.app.core.host.wmarkblank.WmarkblankStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 水印空态判定单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 三种空态文案键与建议键直接钉死，判定优先级按画布过小 → 间距为零 → 透明度为零。
 */
class WmarkblankHostTest {

    private fun host() = WmarkblankHost()

    @Test
    fun `fresh host starts empty with blank copy keys`() {
        val h = host()
        assertEquals(WmarkblankStage.Empty, h.stage)
        assertEquals("", h.state.presentation.copyKey)
        assertEquals("", h.state.presentation.suggestion)
    }

    @Test
    fun `valid layout stays ready with blank keys`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(300, 200, 60, 20, 10, 500, 1L))
        assertEquals(WmarkblankStage.Ready, h.stage)
        assertEquals("", h.state.presentation.copyKey)
        assertEquals(WmarkblankMark.PLAIN, h.lastMark)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `canvas narrower than tile reports too small copy and hint`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(50, 200, 60, 20, 10, 500, 1L))
        assertEquals(WmarkblankStage.Empty, h.stage)
        assertEquals("wmark.blank.canvas_too_small", h.state.presentation.copyKey)
        assertEquals("wmark.blank.canvas_too_small.hint", h.state.presentation.suggestion)
        assertEquals(WmarkblankMark.TOO_SMALL, h.lastMark)
        assertEquals(1, h.stats.tooSmallCount)
    }

    @Test
    fun `canvas shorter than tile reports too small copy and hint`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(300, 30, 60, 20, 10, 500, 1L))
        assertEquals(WmarkblankStage.Empty, h.stage)
        assertEquals("wmark.blank.canvas_too_small", h.state.presentation.copyKey)
    }

    @Test
    fun `zero horizontal gap reports gap zero copy and hint`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(300, 200, 60, 0, 10, 500, 1L))
        assertEquals(WmarkblankStage.Empty, h.stage)
        assertEquals("wmark.blank.gap_zero", h.state.presentation.copyKey)
        assertEquals("wmark.blank.gap_zero.hint", h.state.presentation.suggestion)
        assertEquals(WmarkblankMark.GAP_ZERO, h.lastMark)
        assertEquals(1, h.stats.gapZeroCount)
    }

    @Test
    fun `zero vertical gap reports gap zero copy and hint`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(300, 200, 60, 20, 0, 500, 1L))
        assertEquals(WmarkblankStage.Empty, h.stage)
        assertEquals("wmark.blank.gap_zero", h.state.presentation.copyKey)
    }

    @Test
    fun `zero alpha reports alpha zero copy and hint`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(300, 200, 60, 20, 10, 0, 1L))
        assertEquals(WmarkblankStage.Empty, h.stage)
        assertEquals("wmark.blank.alpha_zero", h.state.presentation.copyKey)
        assertEquals("wmark.blank.alpha_zero.hint", h.state.presentation.suggestion)
        assertEquals(WmarkblankMark.ALPHA_ZERO, h.lastMark)
        assertEquals(1, h.stats.alphaZeroCount)
    }

    @Test
    fun `too small beats gap zero in priority`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(50, 200, 60, 0, 10, 0, 1L))
        assertEquals(WmarkblankStage.Empty, h.stage)
        assertEquals("wmark.blank.canvas_too_small", h.state.presentation.copyKey)
    }

    @Test
    fun `gap zero beats alpha zero in priority`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(300, 200, 60, 0, 10, 0, 1L))
        assertEquals(WmarkblankStage.Empty, h.stage)
        assertEquals("wmark.blank.gap_zero", h.state.presentation.copyKey)
    }

    @Test
    fun `negative canvas width fails with reason`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(-1, 200, 60, 20, 10, 500, 1L))
        assertEquals(WmarkblankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative alpha fails`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(300, 200, 60, 20, 10, -1, 1L))
        assertEquals(WmarkblankStage.Failed, h.stage)
        assertEquals(WmarkblankMark.INVALID, h.lastMark)
    }

    @Test
    fun `alpha above thousand fails`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(300, 200, 60, 20, 10, 1001, 1L))
        assertEquals(WmarkblankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed stage rejects later inspect events`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(-1, 200, 60, 20, 10, 500, 1L))
        h.dispatch(WmarkblankEvent.Inspect(300, 200, 60, 20, 10, 500, 1L))
        assertEquals(WmarkblankStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(300, 200, 60, 20, 10, 0, 1L))
        h.dispatch(WmarkblankEvent.Reset)
        assertEquals(WmarkblankStage.Empty, h.stage)
        assertEquals("", h.state.presentation.copyKey)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `repeating same inspect is idempotent`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(300, 200, 60, 20, 10, 500, 1L))
        h.dispatch(WmarkblankEvent.Inspect(300, 200, 60, 20, 10, 500, 2L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(WmarkblankMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `canvas width equal to tile width stays above too small boundary`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(60, 200, 60, 20, 10, 500, 1L))
        assertEquals(WmarkblankStage.Ready, h.stage)
    }

    @Test
    fun `canvas width one below tile width is too small`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(59, 200, 60, 20, 10, 500, 1L))
        assertEquals(WmarkblankStage.Empty, h.stage)
        assertEquals("wmark.blank.canvas_too_small", h.state.presentation.copyKey)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(WmarkblankEvent.Inspect(300, 200, 60, 0, 10, 0, 1L))
        h.dispatch(WmarkblankEvent.Inspect(300, 200, 60, 20, 10, 500, 1L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["gapZeroCount"])
        val emptySnap = WmarkblankStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
