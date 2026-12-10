package io.legado.app.core.host.vinegarform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 酿缸形制测算测试：正例、边界（0/1/极大/NaN）、非法入参、幂等、空态齐套。
 * 为什么逐条断言具体值：避免占位断言，边界归属与兜底口径在断言里固定下来。
 */
class VinegarFormHostTest {

    private val host = VinegarFormHost()

    @Test
    fun validSpec_returnsOkAndYieldInRange() {
        val result = host.evaluate(FormSpec(100.0, 50.0, 0.1))
        assertEquals(FormErrorCode.OK, result.errorCode)
        assertTrue(result.intensity in 0.0..1.0)
        assertTrue(result.yieldRate in 0.0..0.95)
        assertTrue(result.liquidSolidRatio >= 0.0)
    }

    @Test
    fun vatAtLowerBound_isAccepted() {
        val result = host.evaluate(FormSpec(1.0, 0.1, 0.1))
        assertEquals(FormErrorCode.OK, result.errorCode)
    }

    @Test
    fun vatAtUpperBound_isAccepted() {
        val result = host.evaluate(FormSpec(100000.0, 100.0, 0.1))
        assertEquals(FormErrorCode.OK, result.errorCode)
    }

    @Test
    fun vatZero_returnsVatInvalid() {
        val result = host.evaluate(FormSpec(0.0, 50.0, 0.1))
        assertEquals(FormErrorCode.VAT_INVALID, result.errorCode)
    }

    @Test
    fun vatNegative_returnsVatInvalid() {
        val result = host.evaluate(FormSpec(-5.0, 50.0, 0.1))
        assertEquals(FormErrorCode.VAT_INVALID, result.errorCode)
    }

    @Test
    fun feedZero_guardsDivideZeroWithoutThrow() {
        val result = host.evaluate(FormSpec(10.0, 0.0, 0.1))
        assertEquals(FormErrorCode.OK, result.errorCode)
        assertEquals(0.0, result.liquidSolidRatio, 1e-9)
    }

    @Test
    fun feedNegative_returnsFeedInvalid() {
        val result = host.evaluate(FormSpec(100.0, -1.0, 0.1))
        assertEquals(FormErrorCode.FEED_INVALID, result.errorCode)
    }

    @Test
    fun ratioNegative_returnsRatioInvalid() {
        val result = host.evaluate(FormSpec(100.0, 50.0, -0.05))
        assertEquals(FormErrorCode.RATIO_INVALID, result.errorCode)
    }

    @Test
    fun ratioAboveMax_returnsRatioInvalid() {
        val result = host.evaluate(FormSpec(100.0, 50.0, 0.6))
        assertEquals(FormErrorCode.RATIO_INVALID, result.errorCode)
    }

    @Test
    fun ratioNaN_returnsNonFinite() {
        val result = host.evaluate(FormSpec(100.0, 50.0, Double.NaN))
        assertEquals(FormErrorCode.NON_FINITE, result.errorCode)
    }

    @Test
    fun capacityInfinite_returnsNonFinite() {
        val result = host.evaluate(FormSpec(Double.POSITIVE_INFINITY, 50.0, 0.1))
        assertEquals(FormErrorCode.NON_FINITE, result.errorCode)
    }

    @Test
    fun feedOverCapacity_returnsOverCapacity() {
        val result = host.evaluate(FormSpec(10.0, 50.0, 0.1))
        assertEquals(FormErrorCode.OVER_CAPACITY, result.errorCode)
    }

    @Test
    fun evaluate_isIdempotent() {
        val spec = FormSpec(100.0, 50.0, 0.1)
        val first = host.evaluate(spec)
        val second = host.evaluate(spec)
        assertEquals(first, second)
    }

    @Test
    fun highLoad_intensityClampedToUnitRange() {
        val result = host.evaluate(FormSpec(1000.0, 1.0, 0.5))
        assertEquals(1.0, result.intensity, 1e-9)
    }

    @Test
    fun yieldRate_neverExceedsCap() {
        val result = host.evaluate(FormSpec(1000.0, 1.0, 0.5))
        assertTrue(result.yieldRate <= VinegarFormHost.YIELD_CAP)
        assertTrue(result.yieldRate >= 0.0)
    }

    @Test
    fun statsEmpty_isAllZero() {
        assertEquals(0, VinegarFormStats.Empty.evaluated)
        assertEquals(0, VinegarFormStats.Empty.okCount)
        assertEquals(0, VinegarFormStats.Empty.failedCount)
        assertEquals(0.0, VinegarFormStats.Empty.avgYield, 1e-9)
    }

    @Test
    fun statsApply_aggregatesOkAndFailed() {
        val ok = host.evaluate(FormSpec(100.0, 50.0, 0.1))
        val bad = host.evaluate(FormSpec(0.0, 50.0, 0.1))
        val stats = VinegarFormStats.Empty.apply(ok).apply(bad)
        assertEquals(2, stats.evaluated)
        assertEquals(1, stats.okCount)
        assertEquals(1, stats.failedCount)
        assertNotNull(stats.snapshot())
    }

    @Test
    fun fitOf_suitableForMediumFill() {
        val result = host.evaluate(FormSpec(100.0, 50.0, 0.1))
        assertEquals(FormFit.SUITABLE, host.fitOf(result))
    }

    @Test
    fun summarize_bucketsOkAndInvalid() {
        val summary = host.summarize(
            listOf(FormSpec(100.0, 50.0, 0.1), FormSpec(0.0, 50.0, 0.1))
        )
        assertEquals(2, summary.total)
        assertEquals(1, summary.ok)
        assertEquals(1, summary.invalid)
    }

    @Test
    fun warningCount_reflectsWarnings() {
        val result = host.evaluate(FormSpec(1000.0, 1.0, 0.5))
        assertTrue(host.warningCount(result) >= 1)
    }

    @Test
    fun isSuitable_matchesFit() {
        val result = host.evaluate(FormSpec(100.0, 50.0, 0.1))
        assertTrue(host.isSuitable(result))
    }

    @Test
    fun evaluateBatchIsolatesEachSpecFromBatch() {
        val results = host.evaluateBatch(
            listOf(FormSpec(100.0, 50.0, 0.1), FormSpec(0.0, 50.0, 0.1))
        )
        assertEquals(2, results.size)
        assertNotNull(results[0].errorCode)
        assertNotNull(results[1].errorCode)
    }

    @Test
    fun summarizeBucketsOverCapacitySeparately() {
        val summary = host.summarize(
            listOf(FormSpec(10.0, 50.0, 0.1), FormSpec(100.0, 50.0, 0.1))
        )
        assertEquals(2, summary.total)
        assertEquals(1, summary.ok)
        assertEquals(1, summary.overCapacity)
    }

    @Test
    fun fitOfReturnsUnfitForErrorResult() {
        val bad = host.evaluate(FormSpec(0.0, 50.0, 0.1))
        assertEquals(FormFit.UNFIT, host.fitOf(bad))
    }

    @Test
    fun statsApplyAvgTracksFirstResultYield() {
        val ok = host.evaluate(FormSpec(100.0, 50.0, 0.1))
        val stats = VinegarFormStats.Empty.apply(ok)
        assertEquals(ok.yieldRate, stats.avgYield, 1e-9)
        assertEquals(1, stats.okCount)
    }
}
