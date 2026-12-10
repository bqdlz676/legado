package io.legado.app.core.host.yieldspringweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序 Host 测试：覆盖正常排序、TopK 截断、空态、除零兜底、贡献分解、
 * 两套方案切换、越界截断、幂等与统计聚合。
 */
class YieldSpringHostTest {

    private val host = YieldSpringHost()
    private val stats = YieldSpringStats()

    private fun sampleItems() = listOf(
        YieldSpringWeightItem("A", 0.9, 2.0),
        YieldSpringWeightItem("B", 0.6, 1.0),
        YieldSpringWeightItem("C", 0.8, 3.0),
        YieldSpringWeightItem("D", 0.4, 0.5)
    )

    @Test
    fun balancedRank_returnsAllSortedDescending() {
        val report = host.rank(sampleItems(), YieldSpringScheme.BALANCED, 0)
        assertEquals(4, report.totalItems)
        val scores = report.entries.map { it.score }
        assertEquals(scores.sortedDescending(), scores)
    }

    @Test
    fun resilienceFirst_weightsHighResilience() {
        // X 高回弹高耗绳，Y 低回弹零耗绳；回弹优先方案下 X 应居首。
        val items = listOf(
            YieldSpringWeightItem("X", 1.0, 3.0),
            YieldSpringWeightItem("Y", 0.2, 0.0)
        )
        val report = host.rank(items, YieldSpringScheme.RESILIENCE_FIRST, 1)
        assertEquals("X", report.entries.first().id)
    }

    @Test
    fun topK_truncatesEntriesAndFlags() {
        val report = host.rank(sampleItems(), YieldSpringScheme.BALANCED, 2)
        assertEquals(2, report.entries.size)
        assertTrue(report.truncated)
    }

    @Test
    fun topK_largerThanSize_returnsAllWithoutTruncation() {
        val report = host.rank(sampleItems(), YieldSpringScheme.BALANCED, 100)
        assertEquals(4, report.entries.size)
        assertFalse(report.truncated)
    }

    @Test
    fun emptyItems_returnsEmptyReport_noThrow() {
        val report = host.rank(emptyList(), YieldSpringScheme.BALANCED, 5)
        assertTrue(report.entries.isEmpty())
        assertEquals(0, report.totalItems)
    }

    @Test
    fun zeroMaxUsage_ropeScoreIsOne_noDivideByZero() {
        val items = listOf(
            YieldSpringWeightItem("P", 0.5, 0.0),
            YieldSpringWeightItem("Q", 0.7, 0.0)
        )
        val report = host.rank(items, YieldSpringScheme.BALANCED, 0)
        assertTrue(report.entries.all { it.ropeScore == 1.0 })
    }

    @Test
    fun contributionShares_sumToApproximatelyOne() {
        val report = host.rank(sampleItems(), YieldSpringScheme.BALANCED, 0)
        report.entries.forEach {
            assertEquals(1.0, it.resilienceShare + it.ropeShare, 1e-9)
        }
    }

    @Test
    fun resiliencePart_matchesWeightTimesResilience() {
        val report = host.rank(sampleItems(), YieldSpringScheme.RESILIENCE_FIRST, 1)
        val top = report.entries.first()
        assertEquals(0.7 * top.resilience, top.resiliencePart, 1e-9)
    }

    @Test
    fun schemeSwitch_canChangeTopOne() {
        val items = listOf(
            YieldSpringWeightItem("X", 1.0, 3.0),
            YieldSpringWeightItem("Y", 0.2, 0.0)
        )
        val balanced = host.rank(items, YieldSpringScheme.BALANCED, 1)
        val first = host.rank(items, YieldSpringScheme.RESILIENCE_FIRST, 1)
        assertEquals("Y", balanced.entries.first().id)
        assertEquals("X", first.entries.first().id)
    }

    @Test
    fun repeatedRank_isIdempotent() {
        val first = host.rank(sampleItems(), YieldSpringScheme.BALANCED, 3)
        val second = host.rank(sampleItems(), YieldSpringScheme.BALANCED, 3)
        assertEquals(first.entries.map { it.id }, second.entries.map { it.id })
    }

    @Test
    fun outOfRangeResilience_isClamped() {
        val items = listOf(
            YieldSpringWeightItem("H", 1.5, 1.0),
            YieldSpringWeightItem("L", -0.2, 1.0)
        )
        val report = host.rank(items, YieldSpringScheme.BALANCED, 0)
        val high = report.entries.first { it.id == "H" }
        val low = report.entries.first { it.id == "L" }
        assertEquals(1.0, high.resilience, 1e-9)
        assertEquals(0.0, low.resilience, 1e-9)
    }

    @Test
    fun stats_avgScore_matchesEntries() {
        val report = host.rank(sampleItems(), YieldSpringScheme.BALANCED, 0)
        val summary = stats.summarize(report)
        val expected = report.entries.sumOf { it.score } / report.entries.size
        assertEquals(expected, summary.avgScore, 1e-9)
    }

    @Test
    fun stats_emptyReport_returnsZeroSummary() {
        val report = host.rank(emptyList(), YieldSpringScheme.BALANCED, 0)
        val summary = stats.summarize(report)
        assertEquals(0, summary.entryCount)
        assertEquals(0.0, summary.scoreSpread, 1e-9)
    }

    @Test
    fun stats_scoreSpread_isMaxMinusMin() {
        val report = host.rank(sampleItems(), YieldSpringScheme.BALANCED, 0)
        val summary = stats.summarize(report)
        assertEquals(summary.maxScore - summary.minScore, summary.scoreSpread, 1e-9)
    }

    @Test
    fun compareTopOne_returnsBothSchemeIds() {
        val compare = host.compareTopOne(sampleItems())
        assertTrue(compare[YieldSpringScheme.BALANCED].orEmpty().isNotEmpty())
        assertTrue(compare[YieldSpringScheme.RESILIENCE_FIRST].orEmpty().isNotEmpty())
    }

    @Test
    fun tieItems_tieBrokenByIdAscending() {
        val items = listOf(
            YieldSpringWeightItem("Z", 0.5, 1.0),
            YieldSpringWeightItem("A", 0.5, 1.0)
        )
        val report = host.rank(items, YieldSpringScheme.BALANCED, 0)
        assertEquals("A", report.entries.first().id)
    }

    @Test
    fun negativeUsage_isCoercedToZero() {
        val items = listOf(YieldSpringWeightItem("N", 0.5, -2.0))
        val report = host.rank(items, YieldSpringScheme.BALANCED, 0)
        assertEquals(0.0, report.entries.first().ropeUsage, 1e-9)
    }

    @Test
    fun stats_topOneAgrees_detectsSameWinner() {
        val compare = mapOf(
            YieldSpringScheme.BALANCED to "A",
            YieldSpringScheme.RESILIENCE_FIRST to "A"
        )
        assertTrue(stats.topOneAgrees(compare))
    }

    @Test
    fun topScoreGap_singleEntryReturnsZero() {
        val report = host.rank(listOf(YieldSpringWeightItem("S", 0.5, 1.0)), YieldSpringScheme.BALANCED, 0)
        assertEquals(0.0, host.topScoreGap(report), 1e-9)
    }

    @Test
    fun topScoreGap_twoEntriesEqualsTopMinusRunnerUp() {
        val report = host.rank(sampleItems(), YieldSpringScheme.BALANCED, 0)
        assertEquals(report.entries[0].score - report.entries[1].score, host.topScoreGap(report), 1e-9)
    }

    @Test
    fun tieCount_countsEqualAdjacentScores() {
        val items = listOf(
            YieldSpringWeightItem("Z", 0.5, 1.0),
            YieldSpringWeightItem("A", 0.5, 1.0)
        )
        val report = host.rank(items, YieldSpringScheme.BALANCED, 0)
        assertEquals(1, stats.tieCount(report))
    }

    @Test
    fun emptyReport_topAndBottomEntryIdEmpty() {
        val report = host.rank(emptyList(), YieldSpringScheme.BALANCED, 0)
        assertEquals("", stats.topEntryId(report))
        assertEquals("", stats.bottomEntryId(report))
    }

    @Test
    fun schemeWeights_sumToOne() {
        val (w1, w2) = host.schemeWeights(YieldSpringScheme.BALANCED)
        assertEquals(1.0, w1 + w2, 1e-9)
    }
}
