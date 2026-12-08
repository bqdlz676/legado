package io.legado.app.core.fontfallback.measure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 宽度估算/护栏/报告测试：未知码点默认比例、不丢字符、fallback 计数、clamp 零宽原样返回。
class WidthEstimatorTest {

    @Test
    fun textWidth_knownGlyphs_sumRatios() {
        val glyphs = mapOf(97 to GlyphWidth(97, 0.5f), 98 to GlyphWidth(98, 1.0f))
        val width = WidthEstimator.textWidth("ab", glyphs)
        assertEquals(1.5f, width, 0.0001f)
    }

    @Test
    fun textWidth_unknownCodepoint_usesDefaultRatio() {
        val glyphs = mapOf(97 to GlyphWidth(97, 0.5f))
        // c 未知 → 默认 0.5f；a 已知 0.5f，合计 1.0f。
        val width = WidthEstimator.textWidth("ac", glyphs)
        assertEquals(1.0f, width, 0.0001f)
    }

    @Test
    fun textWidth_doesNotDropCharacters() {
        val report = WidthEstimator.report("abc", emptyMap())
        assertEquals(3, report.glyphCount)
        assertEquals(3, report.fallbackCount)
        assertEquals(1.5f, report.width, 0.0001f)
    }

    @Test
    fun textWidth_surrogatePair_countsOneCodepoint() {
        val report = WidthEstimator.report("a😀", emptyMap())
        assertEquals(2, report.glyphCount)
        assertEquals(2, report.fallbackCount)
        assertTrue(report.width > 0f)
    }

    @Test
    fun textWidth_emptyText_zeroReport() {
        val report = WidthEstimator.report("", emptyMap())
        assertEquals(0, report.glyphCount)
        assertEquals(0, report.fallbackCount)
        assertEquals(0f, report.width, 0.0001f)
    }

    @Test
    fun report_fallbackCount_onlyUnknown() {
        val glyphs = mapOf(97 to GlyphWidth(97, 0.5f), 99 to GlyphWidth(99, 1.0f))
        val report = WidthEstimator.report("abc", glyphs)
        assertEquals(3, report.glyphCount)
        assertEquals(1, report.fallbackCount)
    }

    @Test
    fun clamp_maxWidthNonPositive_passthrough() {
        assertEquals(2.5f, WidthGuard.clamp(2.5f, 0f), 0.0001f)
        assertEquals(3.0f, WidthGuard.clamp(3.0f, -1f), 0.0001f)
    }

    @Test
    fun clamp_positiveMax_truncates() {
        assertEquals(1.0f, WidthGuard.clamp(2.5f, 1.0f), 0.0001f)
        assertEquals(2.0f, WidthGuard.clamp(2.0f, 4.0f), 0.0001f)
    }
}
