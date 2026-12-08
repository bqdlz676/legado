package io.legado.app.core.host.anneallehrblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底包测试（JUnit4）。
 * 覆盖六类缺陷、归一化区间、非法入参不抛异常、幂等、空态与统计归集。
 */
class AnneallehrblankHostTest {

    private val host = AnneallehrblankHost()

    @Test
    fun normalInputIsValidAndUnchanged() {
        val result = host.guard(BlankInput(true, 100.0, 2.0, 60.0))
        assertTrue(result.valid)
        assertFalse(result.fallbackApplied)
        assertEquals(100.0, result.normalizedMassG, 1e-9)
    }

    @Test
    fun emptyParisonReturnsDeterminedObject() {
        val result = host.guard(BlankInput(false, Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankDefect.EMPTY_PARISON.code, result.code)
        assertTrue(!result.valid)
        assertTrue(result.normalizedMassG.isFinite())
        assertTrue(result.normalizedWallMm.isFinite())
        assertTrue(result.normalizedDiameterMm.isFinite())
    }

    @Test
    fun zeroWallIsClassified() {
        val result = host.guard(BlankInput(true, 100.0, 0.0, 60.0))
        assertEquals(BlankDefect.ZERO_WALL.code, result.code)
        // wallMm=0 < WALL_MIN(0.1)，normalize 钳到下限返 CLAMP_MIN（AnneallehrblankHost:102）。
        assertEquals(FieldState.CLAMP_MIN, result.wallState)
    }

    @Test
    fun negativeMassIsClassified() {
        val result = host.guard(BlankInput(true, -5.0, 2.0, 60.0))
        assertEquals(BlankDefect.NEGATIVE_MASS.code, result.code)
        assertTrue(result.normalizedMassG >= BlankBounds.MASS_MIN)
    }

    @Test
    fun allNanIsClassified() {
        val result = host.guard(
            BlankInput(true, Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(BlankDefect.ALL_NAN.code, result.code)
        assertTrue(result.normalizedMassG.isFinite())
    }

    @Test
    fun massAboveMaxIsHuge() {
        val result = host.guard(BlankInput(true, BlankBounds.MASS_MAX + 1.0, 2.0, 60.0))
        assertEquals(BlankDefect.HUGE.code, result.code)
        assertEquals(BlankBounds.MASS_MAX, result.normalizedMassG, 1e-9)
    }

    @Test
    fun wallAboveMaxIsHuge() {
        val result = host.guard(BlankInput(true, 100.0, BlankBounds.WALL_MAX + 1.0, 60.0))
        assertEquals(BlankDefect.HUGE.code, result.code)
        assertEquals(FieldState.CLAMP_MAX, result.wallState)
    }

    @Test
    fun diameterBelowMinIsTiny() {
        val result = host.guard(BlankInput(true, 100.0, 2.0, BlankBounds.DIAM_MIN / 2.0))
        assertEquals(BlankDefect.TINY.code, result.code)
        assertEquals(BlankBounds.DIAM_MIN, result.normalizedDiameterMm, 1e-9)
    }

    @Test
    fun normalizedValuesStayWithinBounds() {
        val result = host.guard(
            BlankInput(true, Double.POSITIVE_INFINITY, -1.0, BlankBounds.DIAM_MAX + 50.0)
        )
        assertTrue(result.normalizedMassG in BlankBounds.MASS_MIN..BlankBounds.MASS_MAX)
        assertTrue(result.normalizedWallMm in BlankBounds.WALL_MIN..BlankBounds.WALL_MAX)
        assertTrue(result.normalizedDiameterMm in BlankBounds.DIAM_MIN..BlankBounds.DIAM_MAX)
    }

    @Test
    fun fallbackValuesAreNotNaN() {
        val result = host.guard(
            BlankInput(true, Double.NaN, Double.NaN, Double.NaN)
        )
        assertFalse(result.normalizedMassG.isNaN())
        assertFalse(result.normalizedWallMm.isNaN())
        assertFalse(result.normalizedDiameterMm.isNaN())
    }

    @Test
    fun sixDefectCodesAreDistinct() {
        val codes = BlankDefect.values().filter { it != BlankDefect.OK }.map { it.code }
        assertEquals(6, codes.distinct().size)
    }

    @Test
    fun mixedExtremeInputsDoNotThrow() {
        val result = host.guard(
            BlankInput(true, Double.NEGATIVE_INFINITY, Double.NaN, -20.0)
        )
        assertTrue(result.code > 0)
        assertTrue(result.normalizedDiameterMm.isFinite())
    }

    @Test
    fun repeatedGuardIsIdempotent() {
        val input = BlankInput(true, 50.0, 1.5, 40.0)
        val first = host.guard(input)
        val second = host.guard(input)
        assertEquals(first.code, second.code)
        assertEquals(first.normalizedMassG, second.normalizedMassG, 1e-9)
    }

    @Test
    fun fallbackAppliedMarksDefects() {
        val ok = host.guard(BlankInput(true, 100.0, 2.0, 60.0))
        val bad = host.guard(BlankInput(true, -1.0, 2.0, 60.0))
        assertFalse(ok.fallbackApplied)
        assertTrue(bad.fallbackApplied)
    }

    @Test
    fun repairReportCarriesStateLabels() {
        val result = host.guard(BlankInput(true, Double.NaN, 2.0, 60.0))
        val report = host.repairReport(result)
        assertTrue(report.contains("兜底默认"))
        assertTrue(report.contains("原值可用"))
    }

    @Test
    fun guideReturnsNonemptyHint() {
        val result = host.guard(BlankInput(true, -5.0, 2.0, 60.0))
        assertTrue(host.guide(result).isNotEmpty())
    }

    @Test
    fun consistencyCheckPassesForNormalized() {
        val result = host.guard(BlankInput(true, 100.0, 2.0, 60.0))
        assertTrue(host.consistent(result))
    }

    @Test
    fun snapshotContainsFixedKeys() {
        host.guard(BlankInput(true, 100.0, 2.0, 60.0))
        val snap = host.snapshot.snapshot()
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("okCount"))
        assertTrue(snap.containsKey("allNanCount"))
        assertTrue(snap.containsKey("clampMinCount"))
    }

    @Test
    fun batchGuardKeepsOrderAndIsolatesDefects() {
        val inputs = listOf(
            BlankInput(true, 100.0, 2.0, 60.0),
            BlankInput(false, Double.NaN, Double.NaN, Double.NaN),
            BlankInput(true, -3.0, 2.0, 60.0)
        )
        val results = host.batchGuard(inputs)
        assertEquals(3, results.size)
        assertTrue(results[0].valid)
        assertEquals(BlankDefect.EMPTY_PARISON.code, results[1].code)
        assertEquals(BlankDefect.NEGATIVE_MASS.code, results[2].code)
    }

    @Test
    fun `describe and guide align with defect`() {
        val ok = host.guard(BlankInput(true, 100.0, 2.0, 60.0))
        assertEquals("正常：料重 100.0 g，壁厚 2.0 mm", host.describe(ok))
        val neg = host.guard(BlankInput(true, -5.0, 2.0, 60.0))
        assertEquals("负料团重：料团重为负，按下限料重出件", host.describe(neg))
        assertEquals("复核称量记录，排除录入负号", host.guide(neg))
        val empty = host.guard(BlankInput(false, Double.NaN, Double.NaN, Double.NaN))
        assertEquals("回到录入环节补料坯信息", host.guide(empty))
    }

    @Test
    fun `stats tally buckets field states and guide`() {
        host.guard(BlankInput(true, 100.0, 2.0, 60.0))
        val neg = host.guard(BlankInput(true, -5.0, 2.0, 60.0))
        host.guard(BlankInput(true, Double.NaN, Double.NaN, Double.NaN))
        host.guide(neg)
        val snap = host.snapshot.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["okCount"])
        assertEquals(2, snap["fallbackAppliedCount"])
        assertEquals(1, snap["negativeMassCount"])
        assertEquals(1, snap["allNanCount"])
        assertEquals(3, snap["fieldFallbackCount"])
        assertEquals(1, snap["clampMinCount"])
        assertEquals(0, snap["clampMaxCount"])
        assertEquals(1, snap["guideServedCount"])
    }

    @Test
    fun `consistency rejects wall not below diameter`() {
        val ok = host.guard(BlankInput(true, 100.0, 2.0, 60.0))
        assertTrue(host.consistent(ok))
        val bad = host.guard(BlankInput(true, 100.0, 60.0, 2.0))
        assertFalse(host.consistent(bad))
    }
}
