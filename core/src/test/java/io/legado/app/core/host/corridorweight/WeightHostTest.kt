package io.legado.app.core.host.corridorweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * corridorweight 单测：双权重排序、TopK、贡献分解、方案切换、并列兜底、非法入参与空态兜底。
 */
class WeightHostTest {

    private val host = WeightHost()
    private val stats = WeightStats()

    private fun sampleSpots(): List<Spot> = listOf(
        Spot("deep", 100.0, 10.0),
        Spot("longstay", 20.0, 90.0),
        Spot("middle", 50.0, 50.0)
    )

    @Test
    fun rank_outputs_descending_order() {
        val r = host.rank(sampleSpots(), WeightScheme.DEPTH_FIRST)
        val scores = r.topK.map { it.totalScore }
        assertTrue(scores == scores.sortedDescending())
    }

    @Test
    fun topk_size_is_respected() {
        val r = host.rank(sampleSpots(), WeightScheme.DEPTH_FIRST, 2)
        assertEquals(2, r.topK.size)
    }

    @Test
    fun decomposition_sums_to_total_score() {
        val r = host.rank(sampleSpots(), WeightScheme.TIME_FIRST)
        for (spot in r.topK) {
            assertEquals(spot.totalScore, spot.depthContribution + spot.timeContribution, 1e-9)
        }
    }

    @Test
    fun depth_first_prefers_deep_spot() {
        val r = host.rank(sampleSpots(), WeightScheme.DEPTH_FIRST)
        assertEquals("deep", r.topK.first().id)
    }

    @Test
    fun time_first_prefers_long_stay_spot() {
        val r = host.rank(sampleSpots(), WeightScheme.TIME_FIRST)
        assertEquals("longstay", r.topK.first().id)
    }

    @Test
    fun two_presets_produce_different_head() {
        val depthHead = host.rank(sampleSpots(), WeightScheme.DEPTH_FIRST).topK.first().id
        val timeHead = host.rank(sampleSpots(), WeightScheme.TIME_FIRST).topK.first().id
        assertTrue(depthHead != timeHead)
    }

    @Test
    fun tie_breaks_by_id_ascending() {
        val tied = listOf(Spot("b", 10.0, 10.0), Spot("a", 10.0, 10.0))
        val r = host.rank(tied, WeightScheme.DEPTH_FIRST)
        assertEquals("a", r.topK.first().id)
    }

    @Test
    fun empty_list_returns_determined_result() {
        val r = host.rank(emptyList(), WeightScheme.DEPTH_FIRST)
        assertTrue(r.topK.isEmpty())
        assertEquals(WeightCode.EMPTY, r.errorCode)
    }

    @Test
    fun k_below_one_returns_error_code() {
        val r = host.rank(sampleSpots(), WeightScheme.DEPTH_FIRST, 0)
        assertEquals(WeightCode.BAD_K, r.errorCode)
    }

    @Test
    fun nan_spot_is_excluded_from_ranking() {
        val mixed = listOf(Spot("ok", 10.0, 10.0), Spot("bad", Double.NaN, 10.0))
        val r = host.rank(mixed, WeightScheme.DEPTH_FIRST)
        assertEquals(1, r.totalSpots)
        assertEquals("ok", r.topK.first().id)
    }

    @Test
    fun huge_values_do_not_crash() {
        val huge = listOf(Spot("h", 1.0e12, 1.0e12))
        val r = host.rank(huge, WeightScheme.DEPTH_FIRST)
        assertTrue(r.isOk)
        assertTrue(r.topK.first().totalScore.isFinite())
    }

    @Test
    fun rank_is_idempotent() {
        val a = host.rank(sampleSpots(), WeightScheme.TIME_FIRST)
        val b = host.rank(sampleSpots(), WeightScheme.TIME_FIRST)
        assertEquals(a.topK.map { it.id }, b.topK.map { it.id })
    }

    @Test
    fun custom_scheme_is_normalized() {
        val scheme = WeightScheme("对半", 2.0, 2.0)
        val r = host.rank(sampleSpots(), scheme)
        assertTrue(r.isOk)
        assertEquals("对半", r.schemeName)
    }

    @Test
    fun invalid_scheme_returns_error_code() {
        val bad = WeightScheme("坏方案", 0.0, 0.0)
        val r = host.rank(sampleSpots(), bad)
        assertEquals(WeightCode.BAD_SCHEME, r.errorCode)
    }

    @Test
    fun stats_shares_sum_to_one() {
        val r = host.rank(sampleSpots(), WeightScheme.DEPTH_FIRST)
        val summary = stats.summarize(r)
        assertEquals(1.0, summary.depthShare + summary.timeShare, 1e-9)
    }

    @Test
    fun compare_schemes_reports_overlap() {
        val a = host.rank(sampleSpots(), WeightScheme.DEPTH_FIRST)
        val b = host.rank(sampleSpots(), WeightScheme.TIME_FIRST)
        val comparison = stats.compareSchemes(a, b)
        assertTrue(comparison.overlapCount >= 0)
    }

    @Test
    fun decomposition_stays_balanced() {
        val r = host.rank(sampleSpots(), WeightScheme.TIME_FIRST)
        assertTrue(stats.decompositionBalanced(r))
    }
}
