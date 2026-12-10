package io.legado.app.core.host.frayedgeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底 Host 测试：空蒲团/零厚度/负直径/全 NaN/极巨/极微各成确定对象，
 * 另覆盖单字段 NaN、非法值不抛异常、幂等与空态统计。
 */
class FrayEdgeHostTest {

    private val host = FrayEdgeHost()
    private val stats = FrayEdgeStats()

    @Test
    fun normalInput_caseNormal_notRecovered() {
        val result = host.resolve(true, 30.0, 5.0, 0.8)
        assertEquals(FrayEdgeBlankResult.CASE_NORMAL, result.caseKey)
        assertFalse(result.recovered)
        assertEquals(FrayEdgeBlankResult.CODE_OK, result.errorCode)
    }

    @Test
    fun emptyRecord_caseEmpty_returnsDefaults() {
        val result = host.resolve(false, Double.NaN, Double.NaN, Double.NaN)
        assertNotNull(result)
        assertEquals(FrayEdgeBlankResult.CASE_EMPTY, result.caseKey)
        assertTrue(result.recovered)
        assertEquals(FrayEdgeBlankResult.DEFAULT_DIAMETER, result.diameterCm, 1e-9)
    }

    @Test
    fun zeroThickness_caseZeroThickness_recovered() {
        val result = host.resolve(true, 30.0, 0.0, 0.8)
        assertEquals(FrayEdgeBlankResult.CASE_ZERO_THICKNESS, result.caseKey)
        assertTrue(result.recovered)
        // h=0.0 经 sanitize 钳到 THICKNESS_MIN(0.5)，非默认厚度 5.0
        assertEquals(FrayEdgeBlankResult.THICKNESS_MIN, result.thicknessCm, 1e-9)
    }

    @Test
    fun negativeDiameter_caseNegative_absThenClamped() {
        val result = host.resolve(true, -30.0, 5.0, 0.8)
        assertEquals(FrayEdgeBlankResult.CASE_NEGATIVE_DIAMETER, result.caseKey)
        assertEquals(30.0, result.diameterCm, 1e-9)
    }

    @Test
    fun allNan_caseAllNan_returnsDefaults() {
        val result = host.resolve(true, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(FrayEdgeBlankResult.CASE_ALL_NAN, result.caseKey)
        assertEquals(FrayEdgeBlankResult.DEFAULT_DIAMETER, result.diameterCm, 1e-9)
        assertEquals(FrayEdgeBlankResult.DEFAULT_THICKNESS, result.thicknessCm, 1e-9)
        assertEquals(FrayEdgeBlankResult.DEFAULT_ROPE, result.ropeDiameterCm, 1e-9)
    }

    @Test
    fun hugeInput_caseHuge_clampedToUpper() {
        val result = host.resolve(true, 500.0, 40.0, 5.0)
        assertEquals(FrayEdgeBlankResult.CASE_HUGE, result.caseKey)
        assertEquals(FrayEdgeBlankResult.DIAMETER_MAX, result.diameterCm, 1e-9)
        assertEquals(FrayEdgeBlankResult.THICKNESS_MAX, result.thicknessCm, 1e-9)
        assertEquals(FrayEdgeBlankResult.ROPE_MAX, result.ropeDiameterCm, 1e-9)
    }

    @Test
    fun tinyInput_caseTiny_clampedToLower() {
        val result = host.resolve(true, 0.2, 0.1, 0.01)
        assertEquals(FrayEdgeBlankResult.CASE_TINY, result.caseKey)
        assertEquals(FrayEdgeBlankResult.DIAMETER_MIN, result.diameterCm, 1e-9)
        assertEquals(FrayEdgeBlankResult.THICKNESS_MIN, result.thicknessCm, 1e-9)
        assertEquals(FrayEdgeBlankResult.ROPE_MIN, result.ropeDiameterCm, 1e-9)
    }

    @Test
    fun everyBranch_returnsNonNullObject() {
        val cases = listOf(
            host.resolve(false, 0.0, 0.0, 0.0),
            host.resolve(true, Double.NaN, Double.NaN, Double.NaN),
            host.resolve(true, -1.0, 2.0, 0.5),
            host.resolve(true, 20.0, 0.0, 0.5),
            host.resolve(true, 300.0, 5.0, 0.5),
            host.resolve(true, 0.3, 5.0, 0.5)
        )
        cases.forEach { assertNotNull(it) }
        assertEquals(6, cases.size)
    }

    @Test
    fun randomBadInputs_doNotThrow() {
        val bad = listOf(
            host.resolve(true, Double.POSITIVE_INFINITY, 5.0, 0.8),
            host.resolve(true, 20.0, Double.NEGATIVE_INFINITY, 0.8),
            host.resolve(true, 20.0, 5.0, Double.NaN),
            host.resolve(true, -20.0, -5.0, -0.8)
        )
        bad.forEach { assertTrue(it.recovered) }
    }

    @Test
    fun repeatedResolve_isIdempotent() {
        val first = host.resolve(true, -30.0, 0.0, 0.8)
        val second = host.resolve(true, -30.0, 0.0, 0.8)
        assertEquals(first.caseKey, second.caseKey)
        assertEquals(first.diameterCm, second.diameterCm, 1e-9)
        assertEquals(first.thicknessCm, second.thicknessCm, 1e-9)
    }

    @Test
    fun stats_talliesSixCasesPlusNormal() {
        val results = listOf(
            host.resolve(false, 0.0, 0.0, 0.0),
            host.resolve(true, 20.0, 0.0, 0.5),
            host.resolve(true, -5.0, 5.0, 0.5),
            host.resolve(true, Double.NaN, Double.NaN, Double.NaN),
            host.resolve(true, 300.0, 5.0, 0.5),
            host.resolve(true, 0.3, 5.0, 0.5),
            host.resolve(true, 30.0, 5.0, 0.8)
        )
        val summary = stats.summarize(results)
        assertEquals(7, summary.total)
        assertEquals(6, summary.recoveredCount)
        assertEquals(1, summary.normalCount)
        assertEquals(1, summary.byCase[FrayEdgeBlankResult.CASE_EMPTY])
    }

    @Test
    fun stats_recoveryRate_recoveredOverTotal() {
        val results = listOf(
            host.resolve(true, 30.0, 5.0, 0.8),
            host.resolve(true, 300.0, 5.0, 0.5)
        )
        val summary = stats.summarize(results)
        assertEquals(0.5, summary.recoveryRate, 1e-9)
    }

    @Test
    fun stats_emptyList_noDivideByZero() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.recoveryRate, 1e-9)
    }

    @Test
    fun negativeRopeDiameter_isRecovered() {
        val result = host.resolve(true, 20.0, 5.0, -0.4)
        assertTrue(result.recovered)
        assertEquals(FrayEdgeBlankResult.ROPE_MIN, result.ropeDiameterCm, 1e-9)
    }

    @Test
    fun singleNanField_fallsBackToDefault() {
        val result = host.resolve(true, Double.NaN, 5.0, 0.8)
        assertTrue(result.recovered)
        assertEquals(FrayEdgeBlankResult.DEFAULT_DIAMETER, result.diameterCm, 1e-9)
    }

    @Test
    fun stats_countOfCase_matchesLabel() {
        val results = listOf(
            host.resolve(true, 300.0, 5.0, 0.5),
            host.resolve(true, 320.0, 5.0, 0.5)
        )
        assertEquals(2, stats.countOfCase(results, FrayEdgeBlankResult.CASE_HUGE))
    }

    @Test
    fun stats_avgRecoveredDiameter_emptyReturnsZero() {
        assertEquals(0.0, stats.averageRecoveredDiameter(emptyList()), 1e-9)
    }

    @Test
    fun stats_avgRecoveredDiameter_avgsOnlyRecovered() {
        val results = listOf(
            host.resolve(true, 300.0, 5.0, 0.5),
            host.resolve(true, 30.0, 5.0, 0.8)
        )
        val avg = stats.averageRecoveredDiameter(results)
        assertEquals(FrayEdgeBlankResult.DIAMETER_MAX, avg, 1e-9)
    }

    @Test
    fun boundary_equal_to_min_max_firstBrokenField_order() {
        val atMin = host.resolve(true, 1.0, 0.5, 0.05)
        assertEquals(FrayEdgeBlankResult.CASE_TINY, atMin.caseKey)
        val atMax = host.resolve(true, 200.0, 30.0, 3.0)
        assertEquals(FrayEdgeBlankResult.CASE_NORMAL, atMax.caseKey)

        assertEquals("diameter", host.firstBrokenField(Double.NaN, 5.0, 0.8))
        assertEquals("thickness", host.firstBrokenField(20.0, Double.NaN, 0.8))
        assertEquals("rope", host.firstBrokenField(20.0, 5.0, Double.NaN))
        assertEquals("none", host.firstBrokenField(20.0, 5.0, 0.8))
    }

    @Test
    fun mixedBatch_recoveryRate_caseRatio_avgSafeDiameter() {
        val results = listOf(
            host.resolve(true, 30.0, 5.0, 0.8),
            host.resolve(true, 300.0, 5.0, 0.5),
            host.resolve(true, 0.3, 5.0, 0.5),
            host.resolve(true, -5.0, 5.0, 0.5)
        )
        val summary = stats.summarize(results)
        assertEquals(4, summary.total)
        assertEquals(3, summary.recoveredCount)
        assertEquals(1, summary.normalCount)
        assertEquals(0.25, stats.ratioOfCase(results, FrayEdgeBlankResult.CASE_HUGE), 1e-9)
        val avg = stats.averageSafeDimensions(results)
        assertEquals((200.0 + 1.0 + 5.0) / 3.0, avg.first, 1e-9)
    }
}
