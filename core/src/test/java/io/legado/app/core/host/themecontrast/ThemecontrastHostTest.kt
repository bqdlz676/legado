package io.legado.app.core.host.themecontrast

import io.legado.app.core.host.themecontrast.TcEvent
import io.legado.app.core.host.themecontrast.TcMark
import io.legado.app.core.host.themecontrast.TcStage
import io.legado.app.core.host.themecontrast.TcSuggestion
import io.legado.app.core.host.themecontrast.ThemecontrastHost
import io.legado.app.core.host.themecontrast.ThemecontrastStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨金可读性单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ThemecontrastHostTest {

    private val black = 0x000000
    private val white = 0xFFFFFF

    private fun contrast(fg: Int, bg: Int, threshold: Int, nowMs: Long = 1000L): ThemecontrastHost {
        val h = ThemecontrastHost()
        h.dispatch(TcEvent.Contrast(fg = fg, bg = bg, threshold = threshold, nowMs = nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty with no evaluations`() {
        val h = ThemecontrastHost()
        assertEquals(TcStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.evaluated)
    }

    @Test
    fun `black on white reaches max ratio twenty one hundred`() {
        val h = contrast(fg = black, bg = white, threshold = 450)
        val e = h.state.entries[0]
        assertEquals(2100, e.ratio100)
    }

    @Test
    fun `white on black reaches max ratio twenty one hundred`() {
        val h = contrast(fg = white, bg = black, threshold = 450)
        val e = h.state.entries[0]
        assertEquals(2100, e.ratio100)
    }

    @Test
    fun `black luma is zero and white luma is thousand`() {
        val h = contrast(fg = black, bg = white, threshold = 450)
        val e = h.state.entries[0]
        assertEquals(0, e.fgLuma)
        assertEquals(1000, e.bgLuma)
    }

    @Test
    fun `identical colors drop ratio to one hundred`() {
        val h = contrast(fg = 0x777777, bg = 0x777777, threshold = 200)
        val e = h.state.entries[0]
        assertEquals(100, e.ratio100)
    }

    @Test
    fun `black on white passes threshold four fifty with no suggestion`() {
        val h = contrast(fg = black, bg = white, threshold = 450)
        val e = h.state.entries[0]
        assertTrue(e.passes)
        assertEquals(TcSuggestion.NONE, e.suggestion)
        assertEquals(1, h.stats.passCount)
    }

    @Test
    fun `dark foreground on light background fails and suggests lighten`() {
        val h = contrast(fg = 0x777777, bg = white, threshold = 450)
        val e = h.state.entries[0]
        assertTrue(!e.passes)
        assertEquals(TcSuggestion.LIGHTEN_FG, e.suggestion)
        assertEquals(203, e.ratio100)
    }

    @Test
    fun `bright foreground on dark background fails and suggests deepen`() {
        val h = contrast(fg = 0x777777, bg = 0x222222, threshold = 450)
        val e = h.state.entries[0]
        assertTrue(!e.passes)
        assertEquals(TcSuggestion.DEEPEN_FG, e.suggestion)
        assertEquals(281, e.ratio100)
    }

    @Test
    fun `threshold above max clamps and degrades`() {
        val h = contrast(fg = black, bg = white, threshold = 3000)
        assertEquals(TcMark.THRESHOLD_CLAMPED, h.lastMark)
        assertEquals(TcStage.Degraded, h.stage)
        assertEquals(1, h.stats.thresholdClampedCount)
    }

    @Test
    fun `threshold below min clamps to one hundred`() {
        val h = contrast(fg = black, bg = white, threshold = -5)
        assertEquals(TcMark.THRESHOLD_CLAMPED, h.lastMark)
        assertEquals(1, h.stats.thresholdClampedCount)
    }

    @Test
    fun `negative foreground color is rejected`() {
        val h = ThemecontrastHost()
        h.dispatch(TcEvent.Contrast(fg = -5, bg = white, threshold = 450, nowMs = 1L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(TcMark.REJECTED, h.lastMark)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `background above white is rejected`() {
        val h = ThemecontrastHost()
        h.dispatch(TcEvent.Contrast(fg = black, bg = 0x1000000, threshold = 450, nowMs = 1L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(TcStage.Empty, h.stage)
    }

    @Test
    fun `negative now ms moves host to failed stage`() {
        val h = ThemecontrastHost()
        h.dispatch(TcEvent.Contrast(fg = black, bg = white, threshold = 450, nowMs = -1L))
        assertEquals(TcStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `two evaluations accumulate entries and success count`() {
        val h = ThemecontrastHost()
        h.dispatch(TcEvent.Contrast(black, white, 450, 1L))
        h.dispatch(TcEvent.Contrast(white, black, 450, 2L))
        assertEquals(2, h.state.evaluated)
        assertEquals(2, h.stats.successCount)
        assertEquals(TcStage.Ready, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = contrast(fg = black, bg = white, threshold = 450)
        h.dispatch(TcEvent.Reset)
        assertEquals(TcStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = contrast(fg = black, bg = white, threshold = 450)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["passCount"])
        val emptySnap = ThemecontrastStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
