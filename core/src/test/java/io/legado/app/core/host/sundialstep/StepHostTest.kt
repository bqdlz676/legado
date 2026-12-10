package io.legado.app.core.host.sundialstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 辰刻分阶测试：五阶命中、边界归属、非法入参、批量统计逐条覆盖。 */
class StepHostTest {

    private val host = StepHost()
    private val stats = StepStats()
    private val cycle = 10.0
    private val bounds = StepGuard.equalBoundaries(cycle)

    @Test
    fun first_rank_low_moment() {
        val r = host.classify(1.0, cycle, bounds)
        assertEquals(StepCode.OK, r.code)
        assertEquals(StepRank.FIRST, r.rank)
    }

    @Test
    fun second_rank() {
        val r = host.classify(3.0, cycle, bounds)
        assertEquals(StepRank.SECOND, r.rank)
    }

    @Test
    fun third_rank() {
        val r = host.classify(5.0, cycle, bounds)
        assertEquals(StepRank.THIRD, r.rank)
    }

    @Test
    fun fourth_rank() {
        val r = host.classify(7.0, cycle, bounds)
        assertEquals(StepRank.FOURTH, r.rank)
    }

    @Test
    fun fifth_rank() {
        val r = host.classify(9.0, cycle, bounds)
        assertEquals(StepRank.FIFTH, r.rank)
    }

    @Test
    fun boundary_b1_goes_high() {
        // 归属写死归高阶：等于 b1 落二更，不落一更。
        val r = host.classify(bounds.b1, cycle, bounds)
        assertEquals(StepRank.SECOND, r.rank)
        assertTrue(r.onBoundary)
    }

    @Test
    fun boundary_b4_goes_fifth() {
        val r = host.classify(bounds.b4, cycle, bounds)
        assertEquals(StepRank.FIFTH, r.rank)
        assertTrue(r.onBoundary)
    }

    @Test
    fun moment_zero_first() {
        val r = host.classify(0.0, cycle, bounds)
        assertEquals(StepRank.FIRST, r.rank)
        assertFalse(r.onBoundary)
    }

    @Test
    fun moment_near_cycle_fifth() {
        val r = host.classify(cycle - 1e-9, cycle, bounds)
        assertEquals(StepRank.FIFTH, r.rank)
    }

    @Test
    fun cycle_zero_error() {
        val r = host.classify(1.0, 0.0, bounds)
        assertEquals(StepCode.ERR_CYCLE, r.code)
    }

    @Test
    fun cycle_nan_error() {
        val r = host.classify(1.0, Double.NaN, bounds)
        assertEquals(StepCode.ERR_CYCLE, r.code)
    }

    @Test
    fun boundaries_non_increasing_error() {
        val bad = StepBoundaries(3.0, 2.0, 6.0, 8.0)
        val r = host.classify(1.0, cycle, bad)
        assertEquals(StepCode.ERR_BOUNDARIES, r.code)
    }

    @Test
    fun boundary_equal_error() {
        val bad = StepBoundaries(2.0, 2.0, 6.0, 8.0)
        val r = host.classify(1.0, cycle, bad)
        assertEquals(StepCode.ERR_BOUNDARIES, r.code)
    }

    @Test
    fun moment_nan_error() {
        val r = host.classify(Double.NaN, cycle, bounds)
        assertEquals(StepCode.ERR_MOMENT_NON_FINITE, r.code)
    }

    @Test
    fun moment_negative_error() {
        val r = host.classify(-0.5, cycle, bounds)
        assertEquals(StepCode.ERR_MOMENT_OOR, r.code)
    }

    @Test
    fun moment_equals_cycle_oor() {
        val r = host.classify(cycle, cycle, bounds)
        assertEquals(StepCode.ERR_MOMENT_OOR, r.code)
    }

    @Test
    fun classify_all_matches_order() {
        val results = host.classifyAll(listOf(1.0, 5.0, 9.0), cycle, bounds)
        assertEquals(3, results.size)
        assertEquals(StepRank.FIRST, results[0].rank)
        assertEquals(StepRank.THIRD, results[1].rank)
        assertEquals(StepRank.FIFTH, results[2].rank)
    }

    @Test
    fun classify_idempotent() {
        val a = host.classify(3.5, cycle, bounds)
        val b = host.classify(3.5, cycle, bounds)
        assertEquals(a.index, b.index)
        assertEquals(a.onBoundary, b.onBoundary)
    }

    @Test
    fun stats_counts_and_dominant() {
        val results = host.classifyAll(listOf(1.0, 3.0, 5.0, 5.5, 9.0), cycle, bounds)
        val report = stats.analyze(results)
        assertEquals(5, report.validCount)
        assertEquals(StepRank.THIRD, report.dominant)
        assertEquals(2, report.counts[StepRank.THIRD.index])
    }

    @Test
    fun stats_boundary_hits() {
        val results = host.classifyAll(listOf(bounds.b1, bounds.b2, 1.0), cycle, bounds)
        val report = stats.analyze(results)
        assertEquals(2, report.boundaryHits)
    }

    @Test
    fun stats_invalid_tally() {
        val results = host.classifyAll(listOf(-1.0, cycle, 3.0), cycle, bounds)
        val report = stats.analyze(results)
        assertEquals(2, report.invalidCount)
        // 依同件多数用例口径：负时刻与等于周期同归 ERR_MOMENT_OOR（moment_negative_error / moment_equals_cycle_oor 同向），错误码集合仅 1 个不同码。
        assertEquals(1, report.invalidCodes.size)
    }

    @Test
    fun stats_empty_report() {
        val report = stats.analyze(emptyList())
        assertEquals(0, report.total)
        assertEquals(StepRank.FIRST, report.dominant)
        assertEquals(0, report.span)
    }

    @Test
    fun transitions_counted_around_valid() {
        val results = host.classifyAll(listOf(1.0, 3.0, 3.0, 5.0), cycle, bounds)
        val report = stats.analyze(results)
        assertEquals(2, report.transitions)
    }

    // 主路径：等于 b2 归高阶三更，不归二更，命中边界标志。
    @Test
    fun boundary_b2_goes_high() {
        val r = host.classify(bounds.b2, cycle, bounds)
        assertEquals(StepRank.THIRD, r.rank)
        assertTrue(r.onBoundary)
    }

    // 边界：等于 b3 归高阶四更，不归三更，命中边界标志。
    @Test
    fun boundary_b3_goes_high() {
        val r = host.classify(bounds.b3, cycle, bounds)
        assertEquals(StepRank.FOURTH, r.rank)
        assertTrue(r.onBoundary)
    }
}
