package io.legado.app.core.host.threshfloorform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 场圃摊晒阶测试：覆盖正常、边界、非法入参、幂等、空态与公式抽查。 */
class ThreshfloorFormHostTest {

    private val host = ThreshfloorFormHost()
    private val stats = ThreshfloorFormStats()

    @Test
    fun normalComputeNonNegative() {
        val r = host.compute(YardInput(100.0, 30.0, 3.0))
        assertTrue(r.dryingRatePerHour >= 0.0)
        assertTrue(r.spreadableGrainTon >= 0.0)
        assertTrue(r.lossRatePct >= 0.0)
        assertEquals(0, r.errorCode)
    }

    @Test
    fun areaZeroSetsAreaError() {
        val r = host.compute(YardInput(0.0, 30.0, 3.0))
        assertTrue(host.hasError(r.errorCode, FormError.ERR_AREA))
        assertEquals(0.0, r.spreadableGrainTon, 1e-9)
    }

    @Test
    fun zeroThicknessSpreadableZero() {
        val r = host.compute(YardInput(100.0, 0.0, 3.0))
        assertEquals(0.0, r.spreadableGrainTon, 1e-9)
    }

    @Test
    fun negativeWindSetsWindError() {
        val r = host.compute(YardInput(100.0, 30.0, -2.0))
        assertTrue(host.hasError(r.errorCode, FormError.ERR_WIND))
    }

    @Test
    fun hugeValueNoExceptionAndClamped() {
        val r = host.compute(YardInput(1.0e16, 1.0e16, 1.0e16))
        assertTrue(host.hasError(r.errorCode, FormError.ERR_AREA))
        assertTrue(r.spreadableGrainTon.isFinite())
        assertTrue(r.dryingRatePerHour.isFinite())
    }

    @Test
    fun nanInputDoesNotThrowAndFlagsNan() {
        val r = host.compute(YardInput(Double.NaN, 30.0, 3.0))
        assertTrue(host.hasError(r.errorCode, FormError.ERR_NAN))
        assertTrue(r.dryingRatePerHour.isFinite())
    }

    @Test
    fun idempotentRecomputeEqual() {
        val input = YardInput(120.0, 25.0, 5.0)
        val first = host.compute(input)
        val second = host.compute(input)
        assertEquals(first.dryingRatePerHour, second.dryingRatePerHour, 1e-12)
        assertEquals(first.spreadableGrainTon, second.spreadableGrainTon, 1e-12)
        assertEquals(first.lossRatePct, second.lossRatePct, 1e-12)
    }

    @Test
    fun dryingRateRisesWithWind() {
        val calm = host.dryingRate(100.0, 30.0, 1.0)
        val breezy = host.dryingRate(100.0, 30.0, 3.0)
        assertTrue(breezy > calm)
    }

    @Test
    fun thickerLayerMoreGrain() {
        val thin = host.spreadableTon(100.0, 15.0)
        val thick = host.spreadableTon(100.0, 30.0)
        assertTrue(thick > thin)
    }

    @Test
    fun lossRateRisesWithWind() {
        val low = host.lossRate(3.0, 30.0)
        val high = host.lossRate(15.0, 30.0)
        assertTrue(high > low)
    }

    @Test
    fun outOfRangeReturnsErrorCodeNotThrow() {
        val r = host.compute(YardInput(-5.0, 400.0, -9.0))
        assertTrue(r.errorCode != 0)
        assertTrue(r.reason.isNotEmpty())
    }

    @Test
    fun statsSummaryCountCorrect() {
        val results = host.computeAll(
            listOf(YardInput(100.0, 30.0, 3.0), YardInput(-1.0, 30.0, 3.0))
        )
        val summary = stats.summarize(results)
        assertEquals(2, summary.count)
        assertEquals(1, summary.validCount)
    }

    @Test
    fun statsEmptyListDeterministic() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.count)
        assertEquals(0.0, summary.totalSpreadableTon, 1e-9)
        assertEquals(0.0, summary.avgDryingRate, 1e-9)
    }

    @Test
    fun bitmaskAreaAndWindBothInvalid() {
        val r = host.compute(YardInput(-1.0, 30.0, -5.0))
        assertTrue(host.hasError(r.errorCode, FormError.ERR_AREA))
        assertTrue(host.hasError(r.errorCode, FormError.ERR_WIND))
    }

    @Test
    fun spreadableTonFormulaSpotCheck() {
        val ton = host.spreadableTon(100.0, 30.0)
        assertEquals(2.34, ton, 1e-9)
    }

    @Test
    fun statsValidRatio() {
        val results = host.computeAll(
            listOf(YardInput(100.0, 30.0, 3.0), YardInput(100.0, 30.0, 3.0), YardInput(-1.0, 30.0, 3.0))
        )
        assertEquals(2.0 / 3.0, stats.validRatio(results), 1e-9)
    }

    // 主路径：风速 0.0 等号为非负下限，合法不置风速错误位，损失率为零。
    @Test
    fun zeroWindAcceptedLowerBound() {
        val r = host.compute(YardInput(100.0, 30.0, 0.0))
        assertEquals(0, r.errorCode)
        assertEquals(0.0, r.lossRatePct, 1e-9)
    }

    // 边界：风速恰在起风线 8.0、厚度恰在闷籽线 60.0 等号，两段均不计损失。
    @Test
    fun lossThresholdsEqualBoundaryAddNoLoss() {
        assertEquals(0.0, host.lossRate(YardLimits.WIND_DUST_MS, YardLimits.THICK_MUSTY_MM), 1e-9)
    }
}
