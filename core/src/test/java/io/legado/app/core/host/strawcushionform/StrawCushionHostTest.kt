package io.legado.app.core.host.strawcushionform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/**
 * 蒲团形制 Host 测试：覆盖正常换算、边界（0/1/极大/NaN/Inf）、非法入参、幂等与空态统计。
 * 断言口径：几何量用 delta 比较；非法入参只认错误码，不要求抛异常。
 */
class StrawCushionHostTest {

    private val host = StrawCushionHost()
    private val stats = StrawCushionStats()

    private fun compute(d: Double, h: Double, r: Double) =
        host.compute(StrawCushionFormInput(d, h, r))

    @Test
    fun normalCompute_isValid() {
        val result = compute(20.0, 5.0, 1.0)
        assertTrue(result.valid)
        assertEquals(StrawCushionFormResult.CODE_OK, result.errorCode)
    }

    @Test
    fun ropeLength_formulaD2HOverR2() {
        // D=20、H=5、r=1：L = 20²·5/1² = 2000，π 与 1/4 已在公式中约去。
        val result = compute(20.0, 5.0, 1.0)
        assertEquals(2000.0, result.ropeLengthCm, 1e-9)
    }

    @Test
    fun seatArea_isCircleArea() {
        // 直径 20 → 半径 10，坐面面积 = π·10²。
        val result = compute(20.0, 5.0, 1.0)
        assertEquals(PI * 100.0, result.seatAreaCm2, 1e-9)
    }

    @Test
    fun coilTurns_isThicknessOverRope() {
        // 厚度 5、绳径 1 → 叠层圈数 5。
        val result = compute(20.0, 5.0, 1.0)
        assertEquals(5.0, result.coilTurns, 1e-9)
    }

    @Test
    fun zeroRopeDiameter_returnsRangeError_noDivideByZero() {
        val result = compute(20.0, 5.0, 0.0)
        assertFalse(result.valid)
        assertEquals(StrawCushionFormResult.CODE_ROPE_RANGE, result.errorCode)
        assertEquals(0.0, result.ropeLengthCm, 1e-9)
    }

    @Test
    fun nanDiameter_returnsFiniteError() {
        val result = compute(Double.NaN, 5.0, 1.0)
        assertFalse(result.valid)
        assertEquals(StrawCushionFormResult.CODE_DIAMETER_NAN, result.errorCode)
    }

    @Test
    fun negativeThickness_returnsRangeError() {
        val result = compute(20.0, -1.0, 1.0)
        assertFalse(result.valid)
        assertEquals(StrawCushionFormResult.CODE_THICKNESS_RANGE, result.errorCode)
    }

    @Test
    fun hugeDiameter_returnsRangeError() {
        val result = compute(500.0, 5.0, 1.0)
        assertFalse(result.valid)
        assertEquals(StrawCushionFormResult.CODE_DIAMETER_RANGE, result.errorCode)
    }

    @Test
    fun tinyDiameter_returnsRangeError() {
        val result = compute(0.2, 5.0, 1.0)
        assertFalse(result.valid)
        assertEquals(StrawCushionFormResult.CODE_DIAMETER_RANGE, result.errorCode)
    }

    @Test
    fun repeatedCompute_isIdempotent() {
        val first = compute(24.0, 6.0, 0.8)
        val second = compute(24.0, 6.0, 0.8)
        assertEquals(first.ropeLengthCm, second.ropeLengthCm, 1e-9)
        assertEquals(first.seatAreaCm2, second.seatAreaCm2, 1e-9)
        assertEquals(first.coilTurns, second.coilTurns, 1e-9)
    }

    @Test
    fun stats_emptyList_returnsZeroSummary() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.avgRopeLengthCm, 1e-9)
        assertTrue(summary.errorCodes.isEmpty())
    }

    @Test
    fun stats_validCount_matchesFilter() {
        val results = listOf(
            compute(20.0, 5.0, 1.0),
            compute(-3.0, 5.0, 1.0),
            compute(30.0, 6.0, 1.2)
        )
        val summary = stats.summarize(results)
        assertEquals(3, summary.total)
        assertEquals(2, summary.validCount)
        assertEquals(1, summary.errorCount)
    }

    @Test
    fun stats_average_noDivideByZero_whenAllInvalid() {
        val results = listOf(
            compute(Double.NaN, 5.0, 1.0),
            compute(20.0, -1.0, 1.0)
        )
        val summary = stats.summarize(results)
        assertEquals(0, summary.validCount)
        assertEquals(0.0, summary.avgRopeLengthCm, 1e-9)
    }

    @Test
    fun invalidResult_geometryFieldsAreZero() {
        val result = compute(20.0, 5.0, 0.0)
        assertEquals(0.0, result.ropeLengthCm, 1e-9)
        assertEquals(0.0, result.coilTurns, 1e-9)
        assertEquals(0.0, result.seatAreaCm2, 1e-9)
    }

    @Test
    fun boundaryMinDiameter_isValid() {
        val result = compute(StrawCushionFormResult.DIAMETER_MIN, 1.0, 0.2)
        assertTrue(result.valid)
    }

    @Test
    fun infiniteDiameter_returnsFiniteError() {
        val result = compute(Double.POSITIVE_INFINITY, 5.0, 1.0)
        assertFalse(result.valid)
        assertEquals(StrawCushionFormResult.CODE_DIAMETER_NAN, result.errorCode)
    }

    @Test
    fun stats_avgCoilTurns_emptyReturnsZero() {
        assertEquals(0.0, stats.avgCoilTurns(emptyList()), 1e-9)
    }

    @Test
    fun stats_errorCodeBreakdown_groupsByCode() {
        val results = listOf(
            compute(20.0, 5.0, 0.0),
            compute(-1.0, 5.0, 1.0),
            compute(20.0, 5.0, 1.0)
        )
        val summary = stats.summarize(results)
        assertEquals(1, summary.errorCodes[StrawCushionFormResult.CODE_ROPE_RANGE])
        assertEquals(1, summary.errorCodes[StrawCushionFormResult.CODE_DIAMETER_RANGE])
    }

    @Test
    fun bundleCount_nonFinite_returnsZero() {
        // 绳长或束长为 Inf/NaN 时不进折算，统一回 0 捆。
        assertEquals(0, host.estimateBundleCount(Double.POSITIVE_INFINITY, 500.0))
        assertEquals(0, host.estimateBundleCount(Double.NaN, 500.0))
        assertEquals(0, host.estimateBundleCount(1200.0, Double.POSITIVE_INFINITY))
        assertEquals(0, host.estimateBundleCount(1200.0, Double.NaN))
    }

    @Test
    fun bundleCount_normal_ceilUp() {
        // 1200 厘米 / 500 厘米每捆 = 2.4，向上取整为 3 捆。
        assertEquals(3, host.estimateBundleCount(1200.0, 500.0))
    }
}
