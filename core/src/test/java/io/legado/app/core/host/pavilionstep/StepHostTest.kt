package io.legado.app.core.host.pavilionstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * pavilionstep 单测：五阶落阶、边界等值归属（写死口径）、非法入参、幂等、空态与汇总兜底。
 */
class StepHostTest {

    private val host = StepHost()
    private val stats = StepStats()

    @Test
    fun score_zero_falls_into_zhang() {
        val r = host.classify(0.0)
        assertEquals(StepRank.ZHANG, r.rank)
    }

    @Test
    fun score_hundred_falls_into_dui() {
        val r = host.classify(100.0)
        assertEquals(StepRank.DUI, r.rank)
    }

    @Test
    fun score_ten_falls_into_zhang() {
        assertEquals(StepRank.ZHANG, host.classify(10.0).rank)
    }

    @Test
    fun boundary_20_equal_belongs_to_tou() {
        // 等值归属写死：20.0 归高阶透，不归障。
        assertEquals(StepRank.TOU, host.classify(20.0).rank)
    }

    @Test
    fun boundary_40_equal_belongs_to_lou() {
        assertEquals(StepRank.LOU, host.classify(40.0).rank)
    }

    @Test
    fun boundary_60_equal_belongs_to_jie() {
        assertEquals(StepRank.JIE, host.classify(60.0).rank)
    }

    @Test
    fun boundary_80_equal_belongs_to_dui() {
        assertEquals(StepRank.DUI, host.classify(80.0).rank)
    }

    @Test
    fun score_39_point_9_stays_in_tou() {
        assertEquals(StepRank.TOU, host.classify(39.9).rank)
    }

    @Test
    fun score_80_point_1_falls_into_dui() {
        assertEquals(StepRank.DUI, host.classify(80.1).rank)
    }

    @Test
    fun nan_score_returns_error_code() {
        val r = host.classify(Double.NaN)
        assertEquals(StepCode.NON_FINITE, r.errorCode)
        assertNull(r.rank)
    }

    @Test
    fun negative_score_returns_error_code() {
        val r = host.classify(-1.0)
        assertEquals(StepCode.BELOW_ZERO, r.errorCode)
    }

    @Test
    fun above_hundred_score_returns_error_code() {
        val r = host.classify(101.0)
        assertEquals(StepCode.ABOVE_HUNDRED, r.errorCode)
    }

    @Test
    fun classify_is_idempotent() {
        val a = host.classify(55.0)
        val b = host.classify(55.0)
        assertEquals(a.rank, b.rank)
        assertEquals(a.label, b.label)
    }

    @Test
    fun five_ranks_are_all_present() {
        assertEquals(5, StepRank.values().size)
    }

    @Test
    fun boundary_table_covers_zero_to_hundred_continuously() {
        val table = stats.boundaryTable()
        assertEquals(0.0, table.first().low, 1e-12)
        assertEquals(100.0, table.last().high, 1e-12)
    }

    @Test
    fun stats_dominant_picks_most_frequent_rank() {
        val results = listOf(
            host.classify(10.0),
            host.classify(25.0),
            host.classify(30.0)
        )
        assertEquals(StepRank.TOU, stats.dominant(results))
    }

    @Test
    fun stats_distribute_empty_list_is_safe() {
        val dist = stats.distribute(emptyList())
        assertEquals(0, dist.validCount)
        assertEquals(0, dist.totalCount)
    }

    @Test
    fun invalid_result_is_not_counted_in_distribution() {
        val results = listOf(host.classify(10.0), host.classify(Double.NaN))
        val dist = stats.distribute(results)
        assertEquals(1, dist.validCount)
        assertEquals(1, dist.invalidCount)
    }
}
