package io.legado.app.core.a2.fontuse2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * fontuse2 三包件（Fallback / Metrics / FontUseStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：回退链按序取首个可用，全缺标 noFont 回落系统默认；
 * 比例 ≤0 判 invalid 取 1；统计快照与操作逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class FontUse2Test {

    /** 正常：链首可用，首选命中，skipped 为 0，不算回退。 */
    @Test
    fun firstAvailableChosen() {
        val fb = Fallback(listOf("A", "B"), setOf("A", "B"))
        assertEquals("A", fb.chosen())
        assertEquals(0, fb.choice.skipped)
        assertFalse(fb.choice.noFont)
    }

    /** 边界：链首不可用，第二个命中，skipped 记被跳过的个数。 */
    @Test
    fun laterAvailableChosenWithSkipped() {
        val fb = Fallback(listOf("A", "B", "C"), setOf("C"))
        assertEquals("C", fb.chosen())
        assertEquals(2, fb.choice.skipped)
        assertFalse(fb.choice.noFont)
    }

    /** 非法输入：整条链全部不可用，标 noFont，回落系统默认标记。 */
    @Test
    fun allMissingNoFontFallback() {
        val fb = Fallback(listOf("A", "B"), emptySet())
        assertTrue(fb.choice.noFont)
        assertEquals(Fallback.SYSTEM_DEFAULT, fb.chosen())
        assertEquals(2, fb.choice.skipped)
    }

    /** 边界：空链直接判 noFont，skipped 为 0，不抛空。 */
    @Test
    fun emptyChainNoFont() {
        val fb = Fallback(emptyList(), emptySet())
        assertTrue(fb.choice.noFont)
        assertEquals(Fallback.SYSTEM_DEFAULT, fb.chosen())
        assertEquals(0, fb.choice.skipped)
    }

    /** 正常：窄体比例字宽小于字号本身。 */
    @Test
    fun narrowWidthSmallerThanFontSize() {
        val w = Metrics.width(20.0, 0.8)
        assertFalse(w.invalid)
        assertEquals(16.0, w.widthPx, 1e-9)
    }

    /** 正常：宽体比例字宽大于字号本身。 */
    @Test
    fun wideWidthLargerThanFontSize() {
        val w = Metrics.width(20.0, 1.2)
        assertFalse(w.invalid)
        assertEquals(24.0, w.widthPx, 1e-9)
    }

    /** 非法输入：比例 ≤0 判 invalid，比例取 1.0，字宽回落字号本身。 */
    @Test
    fun nonPositiveRatioInvalidFallbackOne() {
        val w = Metrics.width(20.0, 0.0)
        assertTrue(w.invalid)
        assertEquals(20.0, w.widthPx, 1e-9)
        val neg = Metrics.width(20.0, -0.5)
        assertTrue(neg.invalid)
        assertEquals(20.0, neg.widthPx, 1e-9)
    }

    /** 非法输入：字号 ≤0 判 invalid，不产出负字宽。 */
    @Test
    fun nonPositiveFontSizeInvalid() {
        val w = Metrics.width(0.0, 1.0)
        assertTrue(w.invalid)
        assertEquals(0.0, w.widthPx, 1e-9)
    }

    /** 正常：行高按字号 × 行高比例估算。 */
    @Test
    fun lineHeightNormal() {
        val h = Metrics.lineHeight(20.0, 1.5)
        assertFalse(h.invalid)
        assertEquals(30.0, h.heightPx, 1e-9)
    }

    /** 非法输入：行高比例 ≤0 判 invalid，回落默认 1.2 倍字号。 */
    @Test
    fun lineHeightInvalidRatio() {
        val h = Metrics.lineHeight(20.0, 0.0)
        assertTrue(h.invalid)
        assertEquals(24.0, h.heightPx, 1e-9)
    }

    /** 正常：比例分带窄/常/宽三档可分；非法比例归 INVALID。 */
    @Test
    fun bandClassifies() {
        assertEquals(RatioBand.NARROW, Metrics.band(0.7))
        assertEquals(RatioBand.NORMAL, Metrics.band(1.0))
        assertEquals(RatioBand.WIDE, Metrics.band(1.3))
        assertEquals(RatioBand.INVALID, Metrics.band(-1.0))
    }

    /** 对账：首选命中不计回退，次选命中计回退，全缺进 noFont。 */
    @Test
    fun recorderChoiceCountersMatch() {
        val recorder = FontUseStatsRecorder()
        recorder.recordChoice(Fallback(listOf("A"), setOf("A")).choice)
        recorder.recordChoice(Fallback(listOf("A", "B"), setOf("B")).choice)
        recorder.recordChoice(Fallback(listOf("A"), emptySet()).choice)
        val stats = recorder.snapshot()
        assertEquals(1L, stats.fallbackCount)
        assertEquals(1L, stats.noFont)
    }

    /** 对账：平均字宽只摊有效样本，invalid 样本不进分母。 */
    @Test
    fun recorderWidthAverageValidOnly() {
        val recorder = FontUseStatsRecorder()
        recorder.recordWidth(Metrics.width(20.0, 0.85))
        recorder.recordWidth(Metrics.width(20.0, 1.15))
        recorder.recordWidth(Metrics.width(20.0, 0.0))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.widthSamples)
        assertEquals(1L, stats.invalid)
        assertEquals((17.0 + 23.0) / 2.0, stats.averageWidth, 1e-9)
    }

    /** 边界：Empty 快照各项归零，平均字宽 0，不除零。 */
    @Test
    fun emptyStatsZeroed() {
        assertEquals(0L, FontUseStats.Empty.fallbackCount)
        assertEquals(0L, FontUseStats.Empty.noFont)
        assertEquals(0L, FontUseStats.Empty.invalid)
        assertEquals(0L, FontUseStats.Empty.widthSamples)
        assertEquals(0.0, FontUseStats.Empty.averageWidth, 1e-9)
    }
}
