package io.legado.app.core.a2.interp2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * interp2 三件（Model / Interp2 / Interp2Stats2）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：分段线性相邻段直线；三次 Hermite 有限差分斜率；
 * LSQ 斜率 Sxy/Sxx、截距 ȳ − slope·x̄、R²=1−SSres/SStot；越界钳端点 CLAMPED，
 * 区间外拟合外延 ASSUMED，空 / 不齐 / 非严格递增 INVALID。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Interp2Test {

    /** 正例：两点直线中点恰为两端点均值 3.0，PLAIN。 */
    @Test
    fun linearBetweenPoints() {
        val s = Interp2.linear(listOf(0.0, 2.0), listOf(1.0, 5.0), 1.0)
        assertEquals(3.0, s.value, 1e-9)
        assertEquals(Mark2.PLAIN, s.mark)
    }

    /** 正例：三段折线在 [1,3] 段中点按段斜率插值得 6.0。 */
    @Test
    fun linearSegmentSlope() {
        val s = Interp2.linear(listOf(0.0, 1.0, 3.0), listOf(0.0, 3.0, 9.0), 2.0)
        assertEquals(6.0, s.value, 1e-9)
        assertEquals(Mark2.PLAIN, s.mark)
    }

    /** 正例：三角折线 Hermite 在段首半程取 1.25（有限差分斜率 2 / 0 / −2 对账）。 */
    @Test
    fun cubicHermiteTriangleHalf() {
        val s = Interp2.cubicHermite(listOf(0.0, 1.0, 2.0), listOf(0.0, 2.0, 0.0), 0.5)
        assertEquals(1.25, s.value, 1e-9)
        assertEquals(Mark2.PLAIN, s.mark)
    }

    /** 正例：完全直线 LSQ 斜率 2、截距 1、R²=1、样本 4。 */
    @Test
    fun lsPerfectLine() {
        val f = Interp2.leastSquaresLine(listOf(0.0, 1.0, 2.0, 3.0), listOf(1.0, 3.0, 5.0, 7.0))
        assertEquals(4, f.sampleCount)
        assertEquals(2.0, f.slope, 1e-9)
        assertEquals(1.0, f.intercept, 1e-9)
        assertEquals(1.5, f.meanX, 1e-9)
        assertEquals(4.0, f.meanY, 1e-9)
        assertEquals(1.0, f.rSquared, 1e-9)
        assertEquals(Mark2.PLAIN, f.mark)
    }

    /** 正例：抖动序列斜率 1.1、截距 1.1、均值 2.75，R² 介于 0 与 1。 */
    @Test
    fun lsNoisyLine() {
        val f = Interp2.leastSquaresLine(listOf(0.0, 1.0, 2.0, 3.0), listOf(1.0, 3.0, 2.0, 5.0))
        assertEquals(1.1, f.slope, 1e-9)
        assertEquals(1.1, f.intercept, 1e-9)
        assertEquals(2.75, f.meanY, 1e-9)
        assertTrue(f.rSquared < 1.0)
        assertTrue(f.rSquared > 0.0)
        assertEquals(0.69142857, f.rSquared, 1e-6)
    }

    /** 正例：拟合线直接求值，x=5 得 11.0。 */
    @Test
    fun fitValueOnLine() {
        val f = Interp2.leastSquaresLine(listOf(0.0, 1.0, 2.0, 3.0), listOf(1.0, 3.0, 5.0, 7.0))
        assertEquals(11.0, Interp2.fitValue(f, 5.0), 1e-9)
    }

    /** 正例：批量线性插值 targets 0/1/2 对齐 0/2/4，整批 PLAIN。 */
    @Test
    fun linearSeriesTargets() {
        val s = Interp2.linearSeries(listOf(0.0, 2.0), listOf(0.0, 4.0), listOf(0.0, 1.0, 2.0))
        assertEquals(3, s.values.size)
        assertEquals(0.0, s.values[0], 1e-9)
        assertEquals(2.0, s.values[1], 1e-9)
        assertEquals(4.0, s.values[2], 1e-9)
        assertTrue(s.marks.all { it == Mark2.PLAIN })
        assertEquals(Mark2.PLAIN, s.mark)
    }

    /** 边界：三次插值取首尾结点值，端点钳回标 CLAMPED。 */
    @Test
    fun cubicEndpointsTakeKnots() {
        val lo = Interp2.cubicHermite(listOf(0.0, 1.0, 2.0), listOf(0.0, 2.0, 0.0), 0.0)
        val hi = Interp2.cubicHermite(listOf(0.0, 1.0, 2.0), listOf(0.0, 2.0, 0.0), 2.0)
        assertEquals(0.0, lo.value, 1e-9)
        assertEquals(0.0, hi.value, 1e-9)
        assertEquals(Mark2.CLAMPED, lo.mark)
        assertEquals(Mark2.CLAMPED, hi.mark)
    }

    /** 边界：单点样本按持平常数兜底，任意查询点均返回该常数，标 ASSUMED。 */
    @Test
    fun singlePointAssumedConstant() {
        val at = Interp2.linear(listOf(5.0), listOf(7.0), 5.0)
        val beyond = Interp2.linear(listOf(5.0), listOf(7.0), 3.0)
        assertEquals(7.0, at.value, 1e-9)
        assertEquals(7.0, beyond.value, 1e-9)
        assertEquals(Mark2.ASSUMED, at.mark)
        assertEquals(Mark2.ASSUMED, beyond.mark)
    }

    /** 边界：查询点低于首结点，钳回首点值，标 CLAMPED。 */
    @Test
    fun outOfRangeClampedLow() {
        val s = Interp2.linear(listOf(0.0, 2.0, 4.0), listOf(1.0, 3.0, 5.0), -1.0)
        assertEquals(1.0, s.value, 1e-9)
        assertEquals(Mark2.CLAMPED, s.mark)
    }

    /** 边界：查询点高于末结点，钳回末点值，标 CLAMPED。 */
    @Test
    fun outOfRangeClampedHigh() {
        val s = Interp2.linear(listOf(0.0, 2.0, 4.0), listOf(1.0, 3.0, 5.0), 6.0)
        assertEquals(5.0, s.value, 1e-9)
        assertEquals(Mark2.CLAMPED, s.mark)
    }

    /** 边界：拟合线在样本区间内 PLAIN；区间外外延推定标 ASSUMED。 */
    @Test
    fun fitExtrapolationMarkedAssumed() {
        val f = Interp2.leastSquaresLine(listOf(0.0, 1.0, 2.0, 3.0), listOf(1.0, 3.0, 5.0, 7.0))
        val inside = Interp2.fitAt(f, 1.5, 0.0, 3.0)
        val outside = Interp2.fitAt(f, 10.0, 0.0, 3.0)
        assertEquals(4.0, inside.value, 1e-9)
        assertEquals(Mark2.PLAIN, inside.mark)
        assertEquals(21.0, outside.value, 1e-9)
        assertEquals(Mark2.ASSUMED, outside.mark)
    }

    /** 正常：画像累加器对账轮次 / 样本 / 三态分桶；Empty 基线等值。 */
    @Test
    fun recorderSnapshotCounters() {
        val recorder = Interp2Stats2Recorder()
        recorder.recordSample(Interp2.linear(listOf(0.0, 2.0), listOf(1.0, 5.0), 1.0))
        recorder.recordSample(Interp2.linear(listOf(5.0), listOf(7.0), 5.0))
        recorder.recordSample(Interp2.linear(listOf(0.0, 2.0, 4.0), listOf(1.0, 3.0, 5.0), 6.0))
        recorder.recordFit(Interp2.leastSquaresLine(listOf(0.0, 1.0, 2.0, 3.0), listOf(1.0, 3.0, 5.0, 7.0)))
        val s = recorder.snapshot()
        assertEquals(4L, s.rounds)
        assertEquals(4L, s.sampleCount)
        assertEquals(1L, s.plainCount)
        assertEquals(1L, s.assumedCount)
        assertEquals(1L, s.clampedCount)
        assertEquals(0L, s.invalidCount)
        assertEquals(Interp2Stats2.Empty, Interp2Stats2Recorder().snapshot())
    }

    /** 非法：空序列、横纵坐标长度不齐、横坐标非严格递增，均占位 NaN 标 INVALID。 */
    @Test
    fun emptyAndMismatchAndNonMonotonicInvalid() {
        val empty = Interp2.linear(emptyList(), emptyList(), 1.0)
        assertTrue(empty.value.isNaN())
        assertEquals(Mark2.INVALID, empty.mark)
        val mismatch = Interp2.linear(listOf(0.0, 1.0), listOf(5.0), 0.5)
        assertTrue(mismatch.value.isNaN())
        assertEquals(Mark2.INVALID, mismatch.mark)
        val nonMonotonic = Interp2.linear(listOf(0.0, 2.0, 1.0), listOf(0.0, 3.0, 4.0), 1.5)
        assertTrue(nonMonotonic.value.isNaN())
        assertEquals(Mark2.INVALID, nonMonotonic.mark)
    }

    /** 边界：三次插值样本恰为两点时退化为线性，标 ASSUMED，不崩不除零。 */
    @Test
    fun cubicTwoPointsLinearFallbackAssumed() {
        val s = Interp2.cubicHermite(listOf(0.0, 2.0), listOf(1.0, 5.0), 1.0)
        assertEquals(3.0, s.value, 1e-9)
        assertEquals(Mark2.ASSUMED, s.mark)
    }
}
