package io.legado.app.core.a2.compute2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * compute2 三件（TextWidthAccumulator / LineBreakWalk / ComputeStats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：宽度表注入；负值 / 非数值字宽判 Invalid 回退默认宽度；零宽记
 * Assumed；预算非正判 Invalid，超上限夹取；超宽单字独占一行记 Clamped；非法路径不抛
 * 异常、不返回 null，一律落到显式三态与兜底值。
 */
class Compute2BatchTest {

    /** 半角字母宽度表直出 1.0，记 Assumed。 */
    private val widthOf: (Char) -> Double = { ch ->
        if (ch in 'A'..'Z' || ch in 'a'..'z') 1.0 else 2.0
    }

    /** 正常：半角字母核定宽度 1.0。 */
    @Test
    fun halfWidthCharMeasuredOne() {
        val out = TextWidthAccumulator.measureChar('a', widthOf)
        assertEquals(1.0, out.value, 1e-9)
        assertEquals(MeasureState.Assumed, out.state)
    }

    /** 正常：全角字符核定宽度 2.0。 */
    @Test
    fun fullWidthCharMeasuredTwo() {
        val out = TextWidthAccumulator.measureChar('中', widthOf)
        assertEquals(2.0, out.value, 1e-9)
        assertEquals(MeasureState.Assumed, out.state)
    }

    /** 非法：宽度表返回负值判 Invalid，兜底默认宽度 1.0，不抛异常。 */
    @Test
    fun negativeWidthFallsBackInvalid() {
        val out = TextWidthAccumulator.measureChar('a') { -1.0 }
        assertEquals(TextWidthAccumulator.FALLBACK_CHAR_WIDTH, out.value, 1e-9)
        assertEquals(MeasureState.Invalid, out.state)
    }

    /** 非法：宽度表返回 NaN 判 Invalid，兜底默认宽度。 */
    @Test
    fun nanWidthFallsBackInvalid() {
        val out = TextWidthAccumulator.measureChar('a') { Double.NaN }
        assertEquals(TextWidthAccumulator.FALLBACK_CHAR_WIDTH, out.value, 1e-9)
        assertEquals(MeasureState.Invalid, out.state)
    }

    /** 边界：宽度表返回零宽视为缺省，记 Assumed 并按兜底宽度计。 */
    @Test
    fun zeroWidthAssumedFallback() {
        val out = TextWidthAccumulator.measureChar('a') { 0.0 }
        assertEquals(TextWidthAccumulator.FALLBACK_CHAR_WIDTH, out.value, 1e-9)
        assertEquals(MeasureState.Assumed, out.state)
    }

    /** 正常：逐字累计 "ab" 宽度为 2.0。 */
    @Test
    fun accumulateSumsCharWidths() {
        val out = TextWidthAccumulator.accumulate("ab", widthOf)
        assertEquals(2.0, out.value, 1e-9)
        assertEquals(MeasureState.Assumed, out.state)
    }

    /** 非法：空文本累计判 Invalid，兜底 0，不抛异常。 */
    @Test
    fun emptyTextIsInvalidZero() {
        val out = TextWidthAccumulator.accumulate("", widthOf)
        assertEquals(0.0, out.value, 1e-9)
        assertEquals(MeasureState.Invalid, out.state)
    }

    /** 边界：预算超过硬上限夹取到 MAX_BUDGET，记 Clamped。 */
    @Test
    fun budgetAboveMaxIsClamped() {
        val out = TextWidthAccumulator.clampBudget(20_000.0)
        assertEquals(TextWidthAccumulator.MAX_BUDGET, out.value, 1e-9)
        assertEquals(MeasureState.Clamped, out.state)
    }

    /** 非法：预算 0 与负值均判 Invalid，兜底 0。 */
    @Test
    fun nonPositiveBudgetIsInvalid() {
        val zero = TextWidthAccumulator.clampBudget(0.0)
        val negative = TextWidthAccumulator.clampBudget(-3.0)
        assertEquals(MeasureState.Invalid, zero.state)
        assertEquals(MeasureState.Invalid, negative.state)
        assertEquals(0.0, zero.value, 1e-9)
    }

    /** 正常：预算 2.0 下四个半角字符贪心切成两行，每行宽度 2.0。 */
    @Test
    fun splitFillsTwoLines() {
        val out = TextWidthAccumulator.splitByBudget("aaaa", 2.0, widthOf)
        assertEquals(2, out.value.size)
        assertTrue(out.value.all { it.width == 2.0 })
        assertEquals(MeasureState.Assumed, out.state)
    }

    /** 边界：单字宽度 2.0 超过预算 1.0，走超宽回退独占一行，记 Clamped。 */
    @Test
    fun overWideCharFallbackClamped() {
        val out = TextWidthAccumulator.splitByBudget("中", 1.0, widthOf)
        assertEquals(1, out.value.size)
        assertEquals(MeasureState.Clamped, out.state)
        assertEquals(2.0, out.value.first().width, 1e-9)
    }

    /** 非法：预算非法时切分返回兜底片段，记 Invalid，不抛异常、不返回空表。 */
    @Test
    fun splitDegenerateBudgetNoThrow() {
        val out = TextWidthAccumulator.splitByBudget("aaaa", -1.0, widthOf)
        assertEquals(1, out.value.size)
        assertEquals(MeasureState.Invalid, out.state)
        assertEquals(0, out.value.first().end)
    }

    /** 正常：行走报告汇总最长行宽与超宽条数。 */
    @Test
    fun walkReportLongestAndOverflow() {
        val report = LineBreakWalk.walk("中a", 1.0, widthOf)
        assertTrue(report.overflowCount >= 1)
        assertEquals(report.longestWidth, report.segments.maxByOrNull { it.width }?.width ?: 0.0, 1e-9)
        assertEquals(report.totalWidth, report.segments.sumOf { it.width }, 1e-9)
    }

    /** 正常：光标断点在预算内累计，返回可落刀下标。 */
    @Test
    fun breakAtCursorFindsCut() {
        val out = LineBreakWalk.breakAtCursor("aaaa", 3, 2.0, widthOf)
        assertEquals(2, out.value)
        assertEquals(MeasureState.Assumed, out.state)
    }

    /** 正常：画像累加器按状态归类计数，空基线各字段归零。 */
    @Test
    fun statsRecorderAccumulatesAndEmptyBaseline() {
        val recorder = ComputeStatsRecorder()
        val good = TextWidthAccumulator.measureChar('a', widthOf)
        val bad = TextWidthAccumulator.measureChar('a') { -1.0 }
        recorder.recordChar(good, good.value)
        recorder.recordChar(bad, bad.value)
        val split = TextWidthAccumulator.splitByBudget("中", 1.0, widthOf)
        split.value.forEach { recorder.recordSegment(it) }
        val stats = recorder.snapshot()
        assertTrue(stats.assumedCount >= 1)
        assertTrue(stats.invalidCount >= 1)
        assertTrue(stats.clampedCount >= 1)
        assertEquals(0L, ComputeStats.Empty.charCount)
        assertEquals(0.0, ComputeStats.Empty.maxLineWidth, 1e-9)
        assertFalse(ComputeStats.Empty === stats)
    }
}
