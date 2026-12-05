package io.legado.app.core.a2.trend2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * trend2 三件（Model / Trend2 / Trend2Stats2）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：x 取等距序号；斜率 Sxy/Sxx；截距 ȳ − slope·x̄；
 * 置信半宽 1.96 × 残差标准差；单点 ASSUMED 持平，空序列 INVALID，窗口超长度 CLAMPED。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Trend2Test {

    /** 正常：完全直线 1..5，斜率 1、截距 1、均值 3、拟合优度 1、残差半宽 0。 */
    @Test
    fun leastSquaresPerfectLine() {
        val r = Trend2.leastSquares(listOf(1.0, 2.0, 3.0, 4.0, 5.0))
        assertEquals(5, r.sampleCount)
        assertEquals(1.0, r.slope, 1e-9)
        assertEquals(1.0, r.intercept, 1e-9)
        assertEquals(3.0, r.mean, 1e-9)
        assertEquals(1.0, r.rSquared, 1e-9)
        assertEquals(0.0, r.confidenceHalfWidth, 1e-9)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 正常：三点滑动均值输出长度 n − 3 + 1，各窗口等权平均对账。 */
    @Test
    fun movingAveragePlainWindowThree() {
        val w = Trend2.movingAverage(listOf(1.0, 2.0, 3.0, 4.0), window = 3)
        assertEquals(3, w.window)
        assertEquals(2, w.series.size)
        assertEquals(2.0, w.series[0], 1e-9)
        assertEquals(3.0, w.series[1], 1e-9)
        assertEquals(Mark2.PLAIN, w.mark)
    }

    /** 正常：按拟合线外推两步，续接为 4、5。 */
    @Test
    fun forecastExtendsLine() {
        val r = Trend2.forecast(listOf(1.0, 2.0, 3.0), steps = 2)
        assertEquals(2, r.forecast.size)
        assertEquals(4.0, r.forecast[0], 1e-9)
        assertEquals(5.0, r.forecast[1], 1e-9)
        assertEquals(Mark2.PLAIN, r.mark)
    }

    /** 正常：抖动序列斜率 0.8、截距 1.4，拟合优度小于 1。 */
    @Test
    fun leastSquaresPositiveSlope() {
        val r = Trend2.leastSquares(listOf(1.0, 3.0, 2.0, 5.0, 4.0))
        assertEquals(0.8, r.slope, 1e-9)
        assertEquals(1.4, r.intercept, 1e-9)
        assertEquals(3.0, r.mean, 1e-9)
        assertTrue(r.rSquared < 1.0)
        assertTrue(r.rSquared > 0.0)
    }

    /** 正常：两点窗口滑动均值为相邻两点平均。 */
    @Test
    fun movingAverageWindowTwo() {
        val w = Trend2.movingAverage(listOf(10.0, 20.0, 30.0), window = 2)
        assertEquals(2, w.series.size)
        assertEquals(15.0, w.series[0], 1e-9)
        assertEquals(25.0, w.series[1], 1e-9)
    }

    /** 边界：单点样本按持平直线兜底，斜率 0、截距即样本值，标 ASSUMED。 */
    @Test
    fun singleSampleAssumed() {
        val r = Trend2.leastSquares(listOf(7.0))
        assertEquals(1, r.sampleCount)
        assertEquals(0.0, r.slope, 1e-9)
        assertEquals(7.0, r.intercept, 1e-9)
        assertEquals(7.0, r.mean, 1e-9)
        assertEquals(Mark2.ASSUMED, r.mark)
    }

    /** 边界：滑动窗口大于序列长度，夹回 n 取全段均值，标 CLAMPED。 */
    @Test
    fun movingAverageWindowClampedToN() {
        val w = Trend2.movingAverage(listOf(1.0, 2.0), window = 5)
        assertEquals(2, w.window)
        assertEquals(1, w.series.size)
        assertEquals(1.5, w.series[0], 1e-9)
        assertEquals(Mark2.CLAMPED, w.mark)
    }

    /** 边界：全等序列斜率 0、截距即常数，拟合优度 1、残差半宽 0。 */
    @Test
    fun flatSeriesRoundedOne() {
        val r = Trend2.leastSquares(listOf(4.0, 4.0, 4.0, 4.0))
        assertEquals(0.0, r.slope, 1e-9)
        assertEquals(4.0, r.intercept, 1e-9)
        assertEquals(1.0, r.rSquared, 1e-9)
        assertEquals(0.0, r.confidenceHalfWidth, 1e-9)
    }

    /** 边界：单点外推三步为同一常数，标 ASSUMED。 */
    @Test
    fun forecastSingleSampleConstant() {
        val r = Trend2.forecast(listOf(7.0), steps = 3)
        assertEquals(3, r.forecast.size)
        assertTrue(r.forecast.all { it == 7.0 })
        assertEquals(Mark2.ASSUMED, r.mark)
    }

    /** 正常：画像累加器对账轮次 / 样本 / 三态分桶，PLAIN 与 ASSUMED 分别入账。 */
    @Test
    fun recorderSnapshotCounters() {
        val recorder = Trend2Stats2Recorder()
        recorder.recordTrend(Trend2.leastSquares(listOf(1.0, 2.0, 3.0, 4.0, 5.0)))
        recorder.recordWindow(Trend2.movingAverage(listOf(1.0, 2.0, 3.0, 4.0), 3))
        recorder.recordTrend(Trend2.leastSquares(listOf(7.0)))
        val s = recorder.snapshot()
        assertEquals(3L, s.rounds)
        assertEquals(6L, s.sampleCount)
        assertEquals(2L, s.plainCount)
        assertEquals(1L, s.assumedCount)
        assertEquals(0L, s.clampedCount)
        assertEquals(0L, s.invalidCount)
        assertEquals(Trend2Stats2.Empty, Trend2Stats2Recorder().snapshot())
    }

    /** 非法：空序列拟合占位归零，标 INVALID，不外推。 */
    @Test
    fun emptySeriesInvalid() {
        val r = Trend2.leastSquares(emptyList())
        assertEquals(0, r.sampleCount)
        assertEquals(0.0, r.slope, 1e-9)
        assertTrue(r.forecast.isEmpty())
        assertEquals(Mark2.INVALID, r.mark)
    }

    /** 非法：空序列滑动窗口返空，标 INVALID。 */
    @Test
    fun movingAverageEmptyInvalid() {
        val w = Trend2.movingAverage(emptyList(), window = 3)
        assertTrue(w.series.isEmpty())
        assertEquals(Mark2.INVALID, w.mark)
    }

    /** 非法：窗口为 0 兜底取 3，标 INVALID，输出仍按三点滑动对账。 */
    @Test
    fun movingAverageInvalidWindowFallback() {
        val w = Trend2.movingAverage(listOf(1.0, 2.0, 3.0, 4.0), window = 0)
        assertEquals(3, w.window)
        assertEquals(2, w.series.size)
        assertEquals(Mark2.INVALID, w.mark)
    }

    /** 非法：外推步数 ≤0，forecast 为空，标 INVALID。 */
    @Test
    fun forecastStepsNonPositiveInvalid() {
        val zero = Trend2.forecast(listOf(1.0, 2.0, 3.0), steps = 0)
        assertTrue(zero.forecast.isEmpty())
        assertEquals(Mark2.INVALID, zero.mark)
        val neg = Trend2.forecast(listOf(1.0, 2.0, 3.0), steps = -2)
        assertTrue(neg.forecast.isEmpty())
        assertEquals(Mark2.INVALID, neg.mark)
    }

    /** 非法：窗口为负同样兜底取 3，标 INVALID，不崩不除零。 */
    @Test
    fun movingAverageWindowNegativeFallback() {
        val w = Trend2.movingAverage(listOf(1.0, 2.0, 3.0), window = -1)
        assertEquals(3, w.window)
        assertEquals(1, w.series.size)
        assertEquals(2.0, w.series[0], 1e-9)
        assertEquals(Mark2.INVALID, w.mark)
    }
}
