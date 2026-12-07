package io.legado.app.core.host.rockeryform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rockeryform 单测：正常测算、边界（0/1/极大/NaN）、非法入参、幂等、空态、汇总兜底。
 * 口径与 FormHost 注释一致：越界返回错误码，不抛异常。
 */
class FormHostTest {

    private val host = FormHost()
    private val stats = FormStats()

    @Test
    fun evaluate_normal_isValid() {
        val r = host.evaluate(10, 6.0, 12.0)
        assertTrue(r.isValid)
        assertEquals(FormCode.OK, r.errorCode)
    }

    @Test
    fun density_grows_with_stones() {
        val low = host.evaluate(2, 4.0, 4.0).densityRatio
        val high = host.evaluate(20, 4.0, 4.0).densityRatio
        assertTrue(high > low)
    }

    @Test
    fun density_drops_with_water_and_corridor() {
        val crowded = host.evaluate(10, 0.0, 0.0).densityRatio
        val open = host.evaluate(10, 10.0, 10.0).densityRatio
        assertTrue(open < crowded)
    }

    @Test
    fun facets_never_negative() {
        val r = host.evaluate(1, 0.0, 1000.0)
        assertTrue(r.visibleFacets >= 0.0)
    }

    @Test
    fun capacity_rounds_down_to_whole_persons() {
        val oneStone = host.evaluate(1, 0.0, 0.0).stayCapacity
        assertEquals(0L, oneStone)
        val twoStones = host.evaluate(2, 0.0, 0.0).stayCapacity
        assertEquals(1L, twoStones)
    }

    @Test
    fun zero_stones_is_valid_boundary() {
        val r = host.evaluate(0, 5.0, 5.0)
        assertTrue(r.isValid)
        assertEquals(0.0, r.densityRatio, 1e-9)
    }

    @Test
    fun zero_water_is_valid_boundary() {
        val r = host.evaluate(5, 0.0, 8.0)
        assertTrue(r.isValid)
    }

    @Test
    fun zero_corridor_is_valid_boundary() {
        val r = host.evaluate(5, 8.0, 0.0)
        assertTrue(r.isValid)
    }

    @Test
    fun negative_stones_returns_bad_code() {
        val r = host.evaluate(-1, 5.0, 5.0)
        assertEquals(FormCode.BAD_STONES, r.errorCode)
        assertNotNull(r.message)
    }

    @Test
    fun water_nan_returns_bad_code() {
        val r = host.evaluate(5, Double.NaN, 5.0)
        assertEquals(FormCode.BAD_WATER, r.errorCode)
    }

    @Test
    fun water_negative_returns_bad_code() {
        val r = host.evaluate(5, -2.0, 5.0)
        assertEquals(FormCode.BAD_WATER, r.errorCode)
    }

    @Test
    fun corridor_nan_returns_bad_code() {
        val r = host.evaluate(5, 5.0, Double.NaN)
        assertEquals(FormCode.BAD_CORRIDOR, r.errorCode)
    }

    @Test
    fun corridor_negative_returns_bad_code() {
        val r = host.evaluate(5, 5.0, -3.0)
        assertEquals(FormCode.BAD_CORRIDOR, r.errorCode)
    }

    @Test
    fun huge_input_does_not_crash() {
        val r = host.evaluate(1_000_000, 1.0e10, 1.0e10)
        assertTrue(r.isValid)
        assertTrue(r.densityRatio.isFinite())
    }

    @Test
    fun evaluate_is_idempotent() {
        val a = host.evaluate(7, 3.5, 9.0)
        val b = host.evaluate(7, 3.5, 9.0)
        assertEquals(a.densityRatio, b.densityRatio, 1e-12)
        assertEquals(a.visibleFacets, b.visibleFacets, 1e-12)
        assertEquals(a.stayCapacity, b.stayCapacity)
    }

    @Test
    fun all_zero_input_returns_determined_object() {
        val r = host.evaluate(0, 0.0, 0.0)
        assertNotNull(r)
        assertTrue(r.isValid)
        assertEquals(0L, r.stayCapacity)
    }

    @Test
    fun stats_summary_empty_list_is_safe() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.validCount)
        assertEquals(0L, summary.totalCapacity)
    }

    @Test
    fun stats_breakdown_counts_invalid_only() {
        val results = listOf(
            host.evaluate(5, 5.0, 5.0),
            host.evaluate(-1, 5.0, 5.0),
            host.evaluate(5, -1.0, 5.0)
        )
        val breakdown = stats.breakdown(results)
        assertEquals(1, breakdown.countOf(FormCode.BAD_STONES))
        assertEquals(1, breakdown.countOf(FormCode.BAD_WATER))
    }
}
