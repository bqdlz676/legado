package io.legado.app.core.host.glyphfit

import io.legado.app.core.host.glyphfit.GlyphfitEvent
import io.legado.app.core.host.glyphfit.GlyphfitHost
import io.legado.app.core.host.glyphfit.GlyphfitStage
import io.legado.app.core.host.glyphfit.FitQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 装字适配单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GlyphfitHostTest {

    private fun fit(host: GlyphfitHost, budget: Int, fontSize: Int, vararg codes: Int, nowMs: Long = 0L) {
        host.dispatch(GlyphfitEvent.Fit(FitQuery(budget, fontSize, codes.toList(), nowMs)))
    }

    @Test
    fun `half glyphs fit whole line ready`() {
        val h = GlyphfitHost()
        fit(h, 10, 10, 0x0061, 0x0062)
        assertEquals(GlyphfitStage.Ready, h.stage)
        assertEquals(2, h.state.result?.fitCount)
        assertEquals(10, h.state.result?.usedWidth)
        assertEquals(0, h.state.result?.leftover)
        assertFalse(h.state.result?.degraded ?: true)
    }

    @Test
    fun `half glyph advance is half font size`() {
        assertEquals(5, GlyphfitHost.advance(0x0061, 10))
        assertEquals(5, GlyphfitHost.advance(0x0039, 10))
    }

    @Test
    fun `cjk glyph advance equals font size`() {
        assertEquals(10, GlyphfitHost.advance(0x4e2d, 10))
        assertEquals(20, GlyphfitHost.advance(0x9fff, 20))
    }

    @Test
    fun `partial overflow reports leftover and reduced size`() {
        val h = GlyphfitHost()
        fit(h, 30, 20, 0x4e2d, 0x6587, 0x5b57)
        assertEquals(GlyphfitStage.Degraded, h.stage)
        assertEquals(1, h.state.result?.fitCount)
        assertEquals(20, h.state.result?.usedWidth)
        assertEquals(10, h.state.result?.leftover)
        assertEquals(10, h.state.result?.reducedSize)
        assertTrue(h.state.result?.degraded ?: false)
    }

    @Test
    fun `exact boundary budget fits one full glyph`() {
        val h = GlyphfitHost()
        fit(h, 20, 20, 0x4e2d)
        assertEquals(GlyphfitStage.Ready, h.stage)
        assertEquals(1, h.state.result?.fitCount)
        assertEquals(20, h.state.result?.usedWidth)
        assertEquals(0, h.state.result?.leftover)
    }

    @Test
    fun `negative budget enters failed`() {
        val h = GlyphfitHost()
        fit(h, -4, 10, 0x4e2d)
        assertEquals(GlyphfitStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `zero font size enters failed`() {
        val h = GlyphfitHost()
        fit(h, 20, 0, 0x4e2d)
        assertEquals(GlyphfitStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `empty sequence enters empty stage`() {
        val h = GlyphfitHost()
        fit(h, 20, 10)
        assertEquals(GlyphfitStage.Empty, h.stage)
        assertEquals(0, h.state.result?.fitCount)
        assertEquals(20, h.state.result?.leftover)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `min size still overflow enters failed`() {
        val h = GlyphfitHost()
        fit(h, 1, 100, 0x4e2d, 0x6587)
        assertEquals(GlyphfitStage.Failed, h.stage)
        assertTrue(h.state.result?.failed ?: false)
        assertEquals(1, h.state.result?.reducedSize)
    }

    @Test
    fun `rare codepoint counted in stats`() {
        val h = GlyphfitHost()
        fit(h, 100, 10, 0x2026, 0x4e2d)
        assertEquals(1, h.stats.rareGlyphs)
    }

    @Test
    fun `reset returns to empty snapshot`() {
        val h = GlyphfitHost()
        fit(h, 10, 10, 0x0061)
        h.dispatch(GlyphfitEvent.Reset)
        assertEquals(GlyphfitStage.Empty, h.stage)
        assertEquals(null, h.state.result)
    }

    @Test
    fun `reduced size never exceeds base size`() {
        val h = GlyphfitHost()
        fit(h, 25, 16, 0x4e2d, 0x6587, 0x5b57, 0x7684)
        assertTrue(h.state.result?.reducedSize ?: 0 <= 16)
        assertTrue(h.state.result?.reducedSize ?: 0 >= 1)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = GlyphfitHost()
        fit(h, 10, 10, 0x0061)
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["degradedCount"])
    }

    @Test
    fun `second query overwrites prior conclusion`() {
        val h = GlyphfitHost()
        fit(h, 100, 10, 0x0061)
        fit(h, 1, 10, 0x4e2d, 0x6587)
        assertEquals(GlyphfitStage.Failed, h.stage)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `半角宽度向下取整与分档边界回查`() {
        assertEquals(5, GlyphfitHost.advance(0x0061, 11))
        assertEquals(GlyphfitClass.Full, GlyphfitHost.classify(0x9fff))
        assertEquals(GlyphfitClass.Half, GlyphfitHost.classify(0x007a))
        assertEquals(GlyphfitClass.Rare, GlyphfitHost.classify(0x0001))
    }

    @Test
    fun `综合批次就绪降级空批失败分项计数回查`() {
        val h = GlyphfitHost()
        fit(h, 10, 10, 0x0061)
        fit(h, 30, 20, 0x4e2d, 0x6587, 0x5b57)
        fit(h, 20, 10)
        fit(h, -4, 10, 0x4e2d)
        val s = h.stats
        assertEquals(4, s.eventTotal)
        assertEquals(3, s.packedBatches)
        assertEquals(1, s.degradedCount)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.failedCount)
    }
}
