package io.legado.app.core.a2.statx2

import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * statx2 三件（Quantile / Histogram / StatxStats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：分位数线性插值；p 越界钳 0..1 标 clamped；空样本返 NaN 标 empty；
 * 直方图等宽分箱，箱数 ≤0 判 invalid 兜底取 10；全等样本标 degenerate 单箱收纳。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Statx2Test {

    /** 正常：奇数样本中位数取中位值。 */
    @Test
    fun quantileMedianOddSample() {
        val q = Quantile.of(listOf(1.0, 2.0, 3.0), 0.5)
        assertFalse(q.empty)
        assertFalse(q.clamped)
        assertEquals(2.0, q.value, 1e-9)
    }

    /** 正常：p=0 取最小值、p=1 取最大值。 */
    @Test
    fun quantileEndpointsTakeExtremes() {
        val samples = listOf(1.0, 2.0, 3.0)
        assertEquals(1.0, Quantile.of(samples, 0.0).value, 1e-9)
        assertEquals(3.0, Quantile.of(samples, 1.0).value, 1e-9)
    }

    /** 正常：相邻样本按小数部分线性插值。 */
    @Test
    fun quantileLinearInterpolationBetweenNeighbors() {
        val q = Quantile.of(listOf(1.0, 2.0, 3.0, 4.0), 0.5)
        assertEquals(2.5, q.value, 1e-9)
    }

    /** 边界：p 大于 1 钳到端点，标 clamped，值取最大值。 */
    @Test
    fun quantileAboveOneIsClamped() {
        val q = Quantile.of(listOf(1.0, 2.0, 3.0), 1.5)
        assertTrue(q.clamped)
        assertEquals(3.0, q.value, 1e-9)
    }

    /** 边界：p 小于 0 钳到端点，标 clamped，值取最小值。 */
    @Test
    fun quantileBelowZeroIsClamped() {
        val q = Quantile.of(listOf(1.0, 2.0, 3.0), -0.2)
        assertTrue(q.clamped)
        assertEquals(1.0, q.value, 1e-9)
    }

    /** 非法：空样本返 NaN 占位，标 empty，不抛异常。 */
    @Test
    fun quantileEmptyReturnsNaN() {
        val q = Quantile.of(emptyList(), 0.5)
        assertTrue(q.empty)
        assertTrue(q.value.isNaN())
        assertFalse(q.clamped)
    }

    /** 正常：等宽分箱各箱计数正确，边界线数为箱数 +1。 */
    @Test
    fun histogramEqualWidthBins() {
        val result = Histogram.build(listOf(1.0, 2.0, 3.0, 4.0, 5.0), bins = 5)
        assertFalse(result.invalid)
        assertFalse(result.degenerate)
        assertEquals(5, result.buckets.size)
        assertEquals(6, result.edges.size)
        assertTrue(result.buckets.all { it == 1L })
    }

    /** 边界：样本全等走退化单箱，全部样本入一箱。 */
    @Test
    fun histogramDegenerateSingleBucket() {
        val result = Histogram.build(listOf(3.0, 3.0, 3.0), bins = 4)
        assertTrue(result.degenerate)
        assertEquals(1, result.buckets.size)
        assertEquals(3L, result.buckets[0])
    }

    /** 非法：箱数 ≤0 判 invalid，兜底取 10 箱，不除零不崩溃。 */
    @Test
    fun histogramInvalidBinsFallbackToTen() {
        val zero = Histogram.build(listOf(1.0, 2.0, 3.0), bins = 0)
        assertTrue(zero.invalid)
        assertEquals(10, zero.buckets.size)
        val neg = Histogram.build(listOf(1.0, 2.0, 3.0), bins = -2)
        assertTrue(neg.invalid)
        assertEquals(10, neg.buckets.size)
    }

    /** 正常：画像累计 empty/clamped/degenerate/invalid 四类事件。 */
    @Test
    fun statsAccumulatesEventMarks() {
        val recorder = StatxStatsRecorder()
        recorder.recordQuantile(Quantile.of(emptyList(), 0.5))
        recorder.recordQuantile(Quantile.of(listOf(1.0, 2.0), 1.5))
        recorder.recordHistogram(Histogram.build(listOf(3.0, 3.0), bins = 3))
        recorder.recordHistogram(Histogram.build(listOf(1.0, 2.0), bins = 0))
        val stats = recorder.snapshot()
        assertEquals(4, stats.statCount)
        assertEquals(1, stats.emptyCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.degenerateCount)
        assertEquals(1, stats.invalidCount)
    }

    /** 正常：描述统计——均值、总体标准差、中位数对账。 */
    @Test
    fun statsDescriptiveMeasures() {
        val recorder = StatxStatsRecorder()
        recorder.submitSamples(listOf(1.0, 2.0, 3.0, 4.0))
        val stats = recorder.snapshot()
        assertEquals(2.5, stats.mean, 1e-9)
        // 总体方差 1.25，标准差 √1.25
        assertEquals(sqrt(1.25), stats.stdDev, 1e-9)
        assertEquals(2.5, stats.median, 1e-9)
    }

    /** 边界：空基线计数归零、描述统计 0。 */
    @Test
    fun emptyBaselineIsAllZero() {
        val empty = StatxStats.Empty
        assertEquals(0L, empty.statCount)
        assertEquals(0.0, empty.mean, 1e-9)
        val fresh = StatxStatsRecorder().snapshot()
        assertEquals(0L, fresh.invalidCount)
        assertEquals(0.0, fresh.median, 1e-9)
    }
}
