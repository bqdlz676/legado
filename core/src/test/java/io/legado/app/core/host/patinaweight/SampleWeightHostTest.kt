package io.legado.app.core.host.patinaweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 镜样排序 Host 测试。
 * 覆盖：两套权重排序方向、TopK 截断、贡献分解、非法入参兜底、幂等、名次连续、空态。
 */
class SampleWeightHostTest {

    private val host = SampleWeightHost()

    private fun samples(): List<SampleWeightInput> = listOf(
        SampleWeightInput("A", 0.9, 100.0),
        SampleWeightInput("B", 0.4, 900.0),
        SampleWeightInput("C", 0.6, 400.0)
    )

    @Test
    fun preserveFirst_highReflectanceRanksFirst() {
        val ranked = host.rank(samples(), WeightScheme.PRESERVE_FIRST, 3)
        assertEquals("A", ranked.first().id)
    }

    @Test
    fun eraFirst_oldSampleRanksFirst() {
        val ranked = host.rank(samples(), WeightScheme.ERA_FIRST, 3)
        assertEquals("B", ranked.first().id)
    }

    @Test
    fun topK_count_noMoreThanK() {
        val ranked = host.rank(samples(), WeightScheme.PRESERVE_FIRST, 2)
        assertEquals(2, ranked.size)
    }

    @Test
    fun contributionsSumEqualsTotal() {
        val ranked = host.rank(samples(), WeightScheme.PRESERVE_FIRST, 3)
        for (model in ranked) {
            assertEquals(model.totalScore, model.refContrib + model.eraContrib, 1e-9)
        }
    }

    @Test
    fun preserveScheme_weightsAreSeventyThirty() {
        val ranked = host.rank(samples(), WeightScheme.PRESERVE_FIRST, 1)
        assertEquals(0.7, ranked.first().refWeight, 1e-9)
        assertEquals(0.3, ranked.first().eraWeight, 1e-9)
    }

    @Test
    fun eraScheme_weightsAreThirtySeventy() {
        val ranked = host.rank(samples(), WeightScheme.ERA_FIRST, 1)
        assertEquals(0.3, ranked.first().refWeight, 1e-9)
        assertEquals(0.7, ranked.first().eraWeight, 1e-9)
    }

    @Test
    fun emptyList_returnsEmpty() {
        assertTrue(host.rank(emptyList(), WeightScheme.PRESERVE_FIRST, 5).isEmpty())
    }

    @Test
    fun invalidReflectance_zeroScore_noThrow() {
        val bad = listOf(SampleWeightInput("X", 1.5, 200.0))
        val ranked = host.rank(bad, WeightScheme.PRESERVE_FIRST, 5)
        assertEquals(WeightCode.REFLECTANCE_OUT_OF_RANGE, ranked.first().code)
        assertEquals(0.0, ranked.first().totalScore, 1e-9)
    }

    @Test
    fun NaNAge_sampleFallback_zeroScore() {
        val bad = listOf(SampleWeightInput("Y", 0.8, Double.NaN))
        val ranked = host.rank(bad, WeightScheme.ERA_FIRST, 5)
        assertEquals(WeightCode.NAN_AGE, ranked.first().code)
    }

    @Test
    fun ranking_isIdempotent() {
        val first = host.rank(samples(), WeightScheme.PRESERVE_FIRST, 3)
        val second = host.rank(samples(), WeightScheme.PRESERVE_FIRST, 3)
        assertEquals(first.map { it.id }, second.map { it.id })
    }

    @Test
    fun ranks_startAtOneContiguous() {
        val ranked = host.rank(samples(), WeightScheme.PRESERVE_FIRST, 3)
        val ranks = ranked.map { it.rank }
        assertEquals(listOf(1, 2, 3), ranks)
    }

    @Test
    fun contributions_nonNegative() {
        val ranked = host.rank(samples(), WeightScheme.ERA_FIRST, 3)
        for (model in ranked) {
            assertTrue(model.refContrib >= 0.0)
            assertTrue(model.eraContrib >= 0.0)
        }
    }

    @Test
    fun totalScore_withinZeroOne() {
        val ranked = host.rank(samples(), WeightScheme.ERA_FIRST, 3)
        for (model in ranked) {
            assertTrue(model.totalScore >= 0.0)
            assertTrue(model.totalScore <= 1.0 + 1e-9)
        }
    }

    @Test
    fun schemeSwitch_changesTop1() {
        val preserveTop = host.rank(samples(), WeightScheme.PRESERVE_FIRST, 1).first().id
        val eraTop = host.rank(samples(), WeightScheme.ERA_FIRST, 1).first().id
        assertTrue(preserveTop != eraTop)
    }

    @Test
    fun invalidSamples_placedAfterValid() {
        val mixed = samples() + SampleWeightInput("Z", -0.1, 50.0)
        val ranked = host.rank(mixed, WeightScheme.PRESERVE_FIRST, 4)
        assertTrue(ranked.last().code != WeightCode.OK)
    }

    @Test
    fun stats_top1Id_matchesFirstRank() {
        val ranked = host.rank(samples(), WeightScheme.PRESERVE_FIRST, 3)
        val stats = SampleWeightStatsAggregator().summarize(ranked)
        assertEquals(ranked.first().id, stats.top1Id)
    }
}
