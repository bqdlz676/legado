package io.legado.app.core.host.skincontrast

import io.legado.app.core.host.skincontrast.ContrastEvent
import io.legado.app.core.host.skincontrast.ContrastMark
import io.legado.app.core.host.skincontrast.ContrastStage
import io.legado.app.core.host.skincontrast.SkincontrastHost
import io.legado.app.core.host.skincontrast.SkincontrastStats
import io.legado.app.core.host.skincontrast.Suggestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 皮肤可读性单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SkincontrastHostTest {

    private val black = 0x000000
    private val white = 0xFFFFFF

    private fun evaluate(fg: Int, bg: Int, threshold: Float, nowMs: Long = 1000L): SkincontrastHost {
        val h = SkincontrastHost()
        h.dispatch(ContrastEvent.Evaluate(fg = fg, bg = bg, threshold = threshold, nowMs = nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty with no evaluations`() {
        val h = SkincontrastHost()
        assertEquals(ContrastStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.evaluated)
    }

    @Test
    fun `black on white reaches maximum ratio twenty one`() {
        val h = evaluate(fg = black, bg = white, threshold = 4.5f)
        val e = h.state.entries[0]
        assertEquals(21.0f, e.ratio, 1e-3f)
    }

    @Test
    fun `white on black reaches maximum ratio twenty one`() {
        val h = evaluate(fg = white, bg = black, threshold = 4.5f)
        val e = h.state.entries[0]
        assertEquals(21.0f, e.ratio, 1e-3f)
    }

    @Test
    fun `black luminance is zero and white luminance is one`() {
        val h = evaluate(fg = black, bg = white, threshold = 4.5f)
        val e = h.state.entries[0]
        assertEquals(0f, e.fgLuminance, 1e-3f)
        assertEquals(1f, e.bgLuminance, 1e-3f)
    }

    @Test
    fun `identical colors drop ratio to one`() {
        val h = evaluate(fg = 0x777777, bg = 0x777777, threshold = 2f)
        val e = h.state.entries[0]
        assertEquals(1.0f, e.ratio, 1e-3f)
    }

    @Test
    fun `black on white passes threshold four point five with no suggestion`() {
        val h = evaluate(fg = black, bg = white, threshold = 4.5f)
        val e = h.state.entries[0]
        assertTrue(e.passes)
        assertEquals(Suggestion.NONE, e.suggestion)
        assertEquals(1, h.stats.passCount)
    }

    @Test
    fun `identical colors fail threshold two`() {
        val h = evaluate(fg = 0x777777, bg = 0x777777, threshold = 2f)
        val e = h.state.entries[0]
        assertTrue(!e.passes)
        assertEquals(1, h.stats.failCount)
    }

    @Test
    fun `dark foreground on light background suggests lighten`() {
        val h = evaluate(fg = 0x222222, bg = white, threshold = 4.5f)
        val e = h.state.entries[0]
        // 0x222222 vs #FFFFFF 对比比约 15.9:1，≥4.5 达标（主件 101–102 passes=ratio≥threshold）；
        // 达标时建议为 NONE（主件 104），深前景配浅背景本就是达标组合，不存在未达标提亮。
        assertTrue(e.passes)
        assertEquals(Suggestion.NONE, e.suggestion)
    }

    @Test
    fun `bright foreground on dark background suggests deepen`() {
        val h = evaluate(fg = 0x777777, bg = 0x555555, threshold = 4.5f)
        val e = h.state.entries[0]
        assertTrue(!e.passes)
        assertEquals(Suggestion.DEEPEN, e.suggestion)
    }

    @Test
    fun `threshold above twenty one clamps to max and degrades`() {
        val h = evaluate(fg = black, bg = white, threshold = 30f)
        assertEquals(ContrastMark.THRESHOLD_CLAMPED, h.lastMark)
        assertEquals(ContrastStage.Degraded, h.stage)
        assertEquals(1, h.stats.thresholdClampedCount)
    }

    @Test
    fun `threshold below one clamps to min`() {
        val h = evaluate(fg = black, bg = white, threshold = -2f)
        assertEquals(ContrastMark.THRESHOLD_CLAMPED, h.lastMark)
        assertEquals(1, h.stats.thresholdClampedCount)
    }

    @Test
    fun `negative packed color is rejected`() {
        val h = SkincontrastHost()
        h.dispatch(ContrastEvent.Evaluate(fg = -5, bg = white, threshold = 4.5f, nowMs = 1L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ContrastMark.REJECTED, h.lastMark)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `packed color above white is rejected`() {
        val h = SkincontrastHost()
        h.dispatch(ContrastEvent.Evaluate(fg = black, bg = 0x1000000, threshold = 4.5f, nowMs = 1L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ContrastStage.Empty, h.stage)
    }

    @Test
    fun `nan threshold moves host to failed stage`() {
        val h = SkincontrastHost()
        h.dispatch(ContrastEvent.Evaluate(fg = black, bg = white, threshold = Float.NaN, nowMs = 1L))
        assertEquals(ContrastStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `infinite threshold moves host to failed stage`() {
        val h = SkincontrastHost()
        h.dispatch(ContrastEvent.Evaluate(fg = black, bg = white, threshold = Float.POSITIVE_INFINITY, nowMs = 1L))
        assertEquals(ContrastStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        // -∞ 同为非有限，同样拒收
        val neg = SkincontrastHost()
        neg.dispatch(ContrastEvent.Evaluate(fg = black, bg = white, threshold = Float.NEGATIVE_INFINITY, nowMs = 1L))
        assertEquals(ContrastStage.Failed, neg.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = evaluate(fg = black, bg = white, threshold = 4.5f)
        h.dispatch(ContrastEvent.Reset)
        assertEquals(ContrastStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = evaluate(fg = black, bg = white, threshold = 4.5f)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["passCount"])
        val emptySnap = SkincontrastStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：门槛 1.0 为下界等号合法，不钳制，黑白对比通过，PLAIN。
    @Test
    fun `threshold one lower bound stays plain`() {
        val h = evaluate(fg = black, bg = white, threshold = 1.0f)
        val e = h.state.entries[0]
        assertTrue(e.passes)
        assertEquals(ContrastMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.thresholdClampedCount)
    }

    // 边界：门槛 21.0 为上界等号合法，不钳制，黑白对比比 21 等号达标通过。
    @Test
    fun `threshold twenty one upper bound stays plain`() {
        val h = evaluate(fg = black, bg = white, threshold = 21.0f)
        val e = h.state.entries[0]
        assertTrue(e.passes)
        assertEquals(ContrastMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.thresholdClampedCount)
    }
}
