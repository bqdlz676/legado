package io.legado.app.core.a2.observer2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * observer2 三包件（SampleTracker / TrendFacade / ObserverStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：满窗出趋势与分桶；样本不足落 Assumed；越界夹回落 Clamped；
 * 畸形输入落 Invalid 且不抛异常；两路计数互不串账；统计分母不除零。
 */
class Observer2Test {

    private fun tracker(window: Int = 4) = SampleTracker(
        windowSize = window,
        lowBound = 0.0,
        highBound = 100.0,
        baseline = 50.0,
    )

    /** 正常：满窗稳步上升，首差分越过死区，趋势判 RISING。 */
    @Test
    fun analyzedRisingTrend() {
        val result = tracker().analyze(
            listOf(
                ReadingSample(0, 10.0),
                ReadingSample(1, 20.0),
                ReadingSample(2, 30.0),
                ReadingSample(3, 40.0),
            ),
        )
        assertTrue(result is ObserveOutcome.Analyzed)
        assertEquals(SampleTrend.RISING, result.trend)
        assertEquals(4, (result as ObserveOutcome.Analyzed).sampleCount)
    }

    /** 正常：满窗稳步下降，趋势判 FALLING。 */
    @Test
    fun analyzedFallingTrend() {
        val result = tracker().analyze(
            listOf(
                ReadingSample(0, 40.0),
                ReadingSample(1, 30.0),
                ReadingSample(2, 20.0),
                ReadingSample(3, 10.0),
            ),
        )
        assertEquals(SampleTrend.FALLING, result.trend)
        assertTrue(result is ObserveOutcome.Analyzed)
    }

    /** 边界：差分落在死区内，趋势判 FLAT，不随轻微抖动改方向。 */
    @Test
    fun flatTrendWithinDeadZone() {
        val result = tracker().analyze(
            listOf(
                ReadingSample(0, 20.0),
                ReadingSample(1, 21.0),
                ReadingSample(2, 19.0),
                ReadingSample(3, 20.0),
            ),
        )
        assertEquals(SampleTrend.FLAT, result.trend)
    }

    /** 边界：样本条数不足满窗，落 Assumed 并报缺口条数，趋势 UNKNOWN。 */
    @Test
    fun insufficientWindowAssumed() {
        val result = tracker().analyze(
            listOf(ReadingSample(0, 10.0), ReadingSample(1, 20.0)),
        )
        assertTrue(result is ObserveOutcome.Assumed)
        assertEquals(2, (result as ObserveOutcome.Assumed).missing)
        assertEquals(SampleTrend.UNKNOWN, result.trend)
    }

    /** 边界：空样本集合落 Assumed，缺口等于满窗要求，不回空指针。 */
    @Test
    fun emptySamplesAssumed() {
        val result = tracker().analyze(emptyList())
        assertTrue(result is ObserveOutcome.Assumed)
        assertEquals(4, (result as ObserveOutcome.Assumed).missing)
    }

    /** 夹回：读数高于上界被夹回，回执 Clamped 带夹回条数。 */
    @Test
    fun outOfRangeHighClamped() {
        val result = tracker().analyze(
            listOf(
                ReadingSample(0, 10.0),
                ReadingSample(1, 20.0),
                ReadingSample(2, 30.0),
                ReadingSample(3, 150.0),
            ),
        )
        assertTrue(result is ObserveOutcome.Clamped)
        assertEquals(1, (result as ObserveOutcome.Clamped).clampedCount)
    }

    /** 非法：时刻戳为负落 Invalid，断言不抛异常且带兜底基线。 */
    @Test
    fun negativeTickInvalid() {
        val result = tracker().analyze(
            listOf(
                ReadingSample(-1, 10.0),
                ReadingSample(1, 20.0),
                ReadingSample(2, 30.0),
                ReadingSample(3, 40.0),
            ),
        )
        assertTrue(result is ObserveOutcome.Invalid)
        assertFalse((result as ObserveOutcome.Invalid).reason.isEmpty())
        assertEquals(50.0, result.baselineUsed, 1e-9)
    }

    /** 非法：读数为 NaN 落 Invalid，不把非有限量带进均值。 */
    @Test
    fun nonFiniteValueInvalid() {
        val result = tracker().analyze(
            listOf(
                ReadingSample(0, Double.NaN),
                ReadingSample(1, 20.0),
                ReadingSample(2, 30.0),
                ReadingSample(3, 40.0),
            ),
        )
        assertTrue(result is ObserveOutcome.Invalid)
    }

    /** 非法：窗口配置非正判失效，分析落 Invalid 并回落默认档位。 */
    @Test
    fun invalidConfigFallsBack() {
        val broken = SampleTracker(0, 0.0, 100.0, 50.0)
        assertTrue(broken.invalid)
        val result = broken.analyze(listOf(ReadingSample(0, 10.0)))
        assertTrue(result is ObserveOutcome.Invalid)
    }

    /** 正常：偏离基线达到 50% 临界线，分桶 CRITICAL。 */
    @Test
    fun criticalBucketWhenDeviationHigh() {
        val result = tracker().analyze(
            listOf(
                ReadingSample(0, 0.0),
                ReadingSample(1, 0.0),
                ReadingSample(2, 0.0),
                ReadingSample(3, 100.0),
            ),
        )
        assertEquals(AnomalyBucket.CRITICAL, result.bucket)
    }

    /** 边界：偏离基线 10% 落轻度预警档 MILD。 */
    @Test
    fun mildBucketAtTenPercent() {
        val result = tracker().analyze(
            listOf(
                ReadingSample(0, 50.0),
                ReadingSample(1, 50.0),
                ReadingSample(2, 50.0),
                ReadingSample(3, 60.0),
            ),
        )
        assertEquals(AnomalyBucket.MILD, result.bucket)
    }

    /** 正常：门面复核满窗且全部在界内，报告充足、无越界、无畸形。 */
    @Test
    fun facadeGateSufficientInRange() {
        val facade = TrendFacade(4, 0.0, 100.0)
        val report = facade.gate(
            listOf(
                ReadingSample(0, 10.0),
                ReadingSample(1, 20.0),
                ReadingSample(2, 30.0),
                ReadingSample(3, 40.0),
            ),
        )
        assertTrue(report.sufficient)
        assertEquals(0, report.outOfRange)
        assertEquals(0, report.malformed)
    }

    /** 夹回：门面数出越界条数，快照 clamped 入账。 */
    @Test
    fun facadeCountsOutOfRange() {
        val facade = TrendFacade(4, 0.0, 100.0)
        facade.gate(
            listOf(
                ReadingSample(0, 10.0),
                ReadingSample(1, 20.0),
                ReadingSample(2, 30.0),
                ReadingSample(3, 150.0),
            ),
        )
        val stats = facade.snapshot()
        assertEquals(1L, stats.clamped)
        assertEquals(0L, stats.invalid)
    }

    /** 统计：空基线占比与均值归零且不除零；有数据后占比可回算。 */
    @Test
    fun statsRatiosDontDivideByZero() {
        assertTrue(ObserverStats.Empty.totalRuns == 0L)
        assertEquals(0.0, ObserverStats.Empty.invalidRatio, 1e-9)
        assertEquals(0.0, ObserverStats.Empty.assumedRatio, 1e-9)
        assertEquals(0.0, ObserverStats.Empty.avgDeviation, 1e-9)

        val tracker = tracker()
        tracker.analyze(
            listOf(
                ReadingSample(0, 10.0),
                ReadingSample(1, 20.0),
                ReadingSample(2, 30.0),
                ReadingSample(3, 40.0),
            ),
        )
        val stats = tracker.snapshot()
        assertEquals(1L, stats.windows)
        assertTrue(stats.avgDeviation > 0.0)
    }

    /** 对账：内核快照不含门面痕迹，门面快照不含内核窗口数，两路不串账。 */
    @Test
    fun twoSidesKeepSeparateAccounts() {
        val tracker = tracker()
        val facade = TrendFacade(4, 0.0, 100.0)
        tracker.analyze(
            listOf(
                ReadingSample(0, 10.0),
                ReadingSample(1, 20.0),
                ReadingSample(2, 30.0),
                ReadingSample(3, 40.0),
            ),
        )
        facade.gate(
            listOf(
                ReadingSample(0, 10.0),
                ReadingSample(1, 20.0),
                ReadingSample(2, 30.0),
                ReadingSample(3, 150.0),
            ),
        )
        val coreStats = tracker.snapshot()
        val facadeStats = facade.snapshot()
        assertEquals(0L, coreStats.assumed)
        assertEquals(0L, coreStats.clamped)
        assertEquals(0L, coreStats.invalid)
        assertEquals(0L, facadeStats.windows)
    }
}
