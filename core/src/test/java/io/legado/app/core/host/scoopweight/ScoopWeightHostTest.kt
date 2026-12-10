package io.legado.app.core.host.scoopweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * weight 包测试：排序、TopK、贡献分解、两套方案切换、坏值清洗、空态与幂等。
 */
class ScoopWeightHostTest {

    private val host = ScoopWeightHost()

    private fun sample() = listOf(
        ScoopWeightItem("a", loadKg = 100.0, precisionScore = 20.0),
        ScoopWeightItem("b", loadKg = 20.0, precisionScore = 90.0),
        ScoopWeightItem("c", loadKg = 60.0, precisionScore = 60.0),
    )

    @Test
    fun rankAll_orderDescendingByTotalScore() {
        val ranked = host.rankAll(sample(), SCHEME_LOAD_FIRST)
        assertEquals(3, ranked.size)
        assertEquals("a", ranked.first().item.id)
    }

    @Test
    fun takeTopK_truncatesToK() {
        val top = host.takeTopK(sample(), 2, SCHEME_LOAD_FIRST)
        assertEquals(2, top.size)
        assertEquals(1, top.first().rank)
    }

    @Test
    fun schemeA_prefersLoadCapacity() {
        val top = host.takeTopK(sample(), 1, SCHEME_LOAD_FIRST)
        assertEquals("a", top.first().item.id)
    }

    @Test
    fun schemeB_prefersPrecision() {
        val top = host.takeTopK(sample(), 1, SCHEME_PRECISION_FIRST)
        assertEquals("b", top.first().item.id)
    }

    @Test
    fun decomposition_segmentsSumToTotal() {
        val ranked = host.rankAll(sample(), SCHEME_LOAD_FIRST)
        ranked.forEach {
            assertEquals(it.totalScore, it.loadSegment + it.precSegment, 1e-9)
        }
    }

    @Test
    fun emptyItems_returnsEmptyList() {
        assertTrue(host.rankAll(emptyList(), SCHEME_LOAD_FIRST).isEmpty())
        assertTrue(host.takeTopK(emptyList(), 3, SCHEME_LOAD_FIRST).isEmpty())
    }

    @Test
    fun nanLoad_isClampedToZero() {
        val items = listOf(ScoopWeightItem("x", Double.NaN, 50.0))
        val ranked = host.rankAll(items, SCHEME_LOAD_FIRST)
        assertEquals(0.0, ranked.first().loadNorm, 1e-9)
    }

    @Test
    fun negativeLoad_isClampedToZero() {
        val items = listOf(ScoopWeightItem("x", -10.0, 50.0))
        val ranked = host.rankAll(items, SCHEME_PRECISION_FIRST)
        assertEquals(0.0, ranked.first().loadSegment, 1e-9)
    }

    @Test
    fun singleItem_getsFirstRank() {
        val ranked = host.rankAll(listOf(ScoopWeightItem("only", 1.0, 1.0)), SCHEME_LOAD_FIRST)
        assertEquals(1, ranked.first().rank)
    }

    @Test
    fun equalScores_keepStableOrderAndSequentialRanks() {
        val items = listOf(
            ScoopWeightItem("p", 50.0, 50.0),
            ScoopWeightItem("q", 50.0, 50.0),
        )
        val ranked = host.rankAll(items, SCHEME_LOAD_FIRST)
        assertEquals("p", ranked[0].item.id)
        assertEquals("q", ranked[1].item.id)
    }

    @Test
    fun schemeSwitch_weightsDiffer() {
        val schemeA = host.schemeOf(SCHEME_LOAD_FIRST)
        val schemeB = host.schemeOf(SCHEME_PRECISION_FIRST)
        assertTrue(schemeA.wLoad > schemeB.wLoad)
        assertTrue(schemeA.wPrecision < schemeB.wPrecision)
        assertEquals(1.0, schemeA.weightSum, 1e-9)
    }

    @Test
    fun stats_overlapBetweenSchemes() {
        val stats = summarizeWeight(sample(), 2, host)
        assertEquals(3, stats.total)
        assertTrue(stats.overlapCount >= 0)
        assertTrue(stats.overlapRate >= 0.0 && stats.overlapRate <= 1.0)
    }

    @Test
    fun idempotent_rankAllTwiceEqual() {
        val first = host.rankAll(sample(), SCHEME_LOAD_FIRST)
        val second = host.rankAll(sample(), SCHEME_LOAD_FIRST)
        assertEquals(first, second)
    }

    @Test
    fun zeroMaxLoad_doesNotDivideByZero() {
        val items = listOf(
            ScoopWeightItem("x", 0.0, 80.0),
            ScoopWeightItem("y", 0.0, 60.0),
        )
        val ranked = host.rankAll(items, SCHEME_LOAD_FIRST)
        ranked.forEach { assertEquals(0.0, it.loadNorm, 1e-9) }
    }

    @Test
    fun segments_areNonNegative() {
        val ranked = host.rankAll(sample(), SCHEME_PRECISION_FIRST)
        ranked.forEach {
            assertTrue(it.loadSegment >= 0.0)
            assertTrue(it.precSegment >= 0.0)
        }
    }

    @Test
    fun overfullPrecision_isClampedToFullScore() {
        val items = listOf(ScoopWeightItem("x", 10.0, 150.0))
        val ranked = host.rankAll(items, SCHEME_PRECISION_FIRST)
        assertEquals(1.0, ranked.first().precNorm, 1e-9)
    }
}
