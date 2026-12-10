package io.legado.app.core.host.chaffgateweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChaffgateweightHostTest {

    private fun item(id: String, rate: Double, effort: Double) =
        TripItem(id = id, grainRate = rate, effort = effort)

    @Test
    fun ranking_descByTotalScore() {
        val host = ChaffgateweightHost()
        val spec = WeightSpec(
            items = listOf(item("A", 0.8, 2.0), item("B", 0.6, 0.5), item("C", 0.9, 4.0)),
            scheme = WeightScheme.BALANCED,
            topK = 3,
        )
        val report = host.rank(spec)
        assertEquals(listOf("B", "A", "C"), report.allScores.map { it.itemId })
    }

    @Test
    fun balancedScheme_weightsApplied() {
        val host = ChaffgateweightHost()
        val report = host.rank(
            WeightSpec(listOf(item("A", 0.8, 2.0)), WeightScheme.BALANCED, 1),
        )
        val score = report.allScores.first()
        val expected = 0.5 * 0.8 + 0.5 * (1.0 / 3.0)
        assertEquals(expected, score.totalScore, 1e-9)
    }

    @Test
    fun priorityScheme_changesOrder() {
        val host = ChaffgateweightHost()
        val items = listOf(item("A", 0.8, 2.0), item("B", 0.6, 0.5), item("C", 0.9, 4.0))
        val balanced = host.rank(WeightSpec(items, WeightScheme.BALANCED, 3)).allScores
        val priority = host.rank(WeightSpec(items, WeightScheme.PRIORITY_GRAIN, 3)).allScores
        assertFalse(balanced.map { it.itemId } == priority.map { it.itemId })
        assertEquals("C", priority.first().itemId)
    }

    @Test
    fun topK_sizeRespected() {
        val host = ChaffgateweightHost()
        val report = host.rank(
            WeightSpec(
                listOf(item("A", 0.8, 2.0), item("B", 0.6, 0.5), item("C", 0.9, 4.0)),
                WeightScheme.BALANCED,
                topK = 2,
            ),
        )
        assertEquals(2, report.topK.size)
    }

    @Test
    fun decomposition_keepsBothSegments() {
        val host = ChaffgateweightHost()
        val report = host.rank(
            WeightSpec(listOf(item("A", 0.8, 2.0)), WeightScheme.BALANCED, 1),
        )
        val score = report.allScores.first()
        assertEquals(0.8, score.grainScore, 1e-9)
        assertEquals(1.0 / 3.0, score.effortScore, 1e-9)
    }

    @Test
    fun lowerEffort_ranksHigherAtEqualRate() {
        val host = ChaffgateweightHost()
        val report = host.rank(
            WeightSpec(
                listOf(item("D", 0.5, 3.0), item("E", 0.5, 1.0)),
                WeightScheme.BALANCED,
                2,
            ),
        )
        assertEquals("E", report.allScores.first().itemId)
    }

    @Test
    fun emptyList_reportsEmptyListError() {
        val host = ChaffgateweightHost()
        val report = host.rank(WeightSpec(emptyList(), WeightScheme.BALANCED, 3))
        assertFalse(report.valid)
        assertEquals(WeightError.EMPTY_LIST, report.error)
        assertNotNull(report.topK)
        assertNotNull(report.allScores)
    }

    @Test
    fun invalidRate_excludedFromRanking() {
        val host = ChaffgateweightHost()
        val report = host.rank(
            WeightSpec(listOf(item("X", 1.5, 1.0), item("Y", 0.6, 1.0)), WeightScheme.BALANCED, 2),
        )
        assertEquals(1, report.validCount)
        assertEquals(1, report.invalidCount)
    }

    @Test
    fun invalidEffort_excludedFromRanking() {
        val host = ChaffgateweightHost()
        val report = host.rank(
            WeightSpec(listOf(item("X", 0.6, -1.0), item("Y", 0.6, 1.0)), WeightScheme.BALANCED, 2),
        )
        assertEquals(1, report.invalidCount)
    }

    @Test
    fun effortScore_staysInUnitRange() {
        val host = ChaffgateweightHost()
        val report = host.rank(
            WeightSpec(listOf(item("A", 0.7, 0.0), item("B", 0.7, 100.0)), WeightScheme.BALANCED, 2),
        )
        report.allScores.forEach {
            assertTrue(it.effortScore in 0.0..1.0)
        }
    }

    @Test
    fun resultNeverNull() {
        val host = ChaffgateweightHost()
        val report = host.rank(WeightSpec(emptyList(), WeightScheme.PRIORITY_GRAIN, 1))
        assertNotNull(report)
        assertNotNull(report.scheme)
    }

    @Test
    fun repeatedRank_idempotent() {
        val host = ChaffgateweightHost()
        val spec = WeightSpec(
            listOf(item("A", 0.8, 2.0), item("B", 0.6, 0.5)),
            WeightScheme.BALANCED,
            2,
        )
        val first = host.rank(spec)
        val second = host.rank(spec)
        assertEquals(first.allScores.map { it.itemId }, second.allScores.map { it.itemId })
    }

    @Test
    fun reset_restoresEmpty() {
        val host = ChaffgateweightHost()
        host.rank(WeightSpec(listOf(item("A", 0.8, 2.0)), WeightScheme.BALANCED, 1))
        host.dispatch(ChaffgateweightAction.Reset)
        assertEquals(0, host.stats().rankCount)
        assertFalse(host.report().valid)
    }

    @Test
    fun ranks_startAtOne() {
        val host = ChaffgateweightHost()
        val report = host.rank(
            WeightSpec(listOf(item("A", 0.8, 2.0), item("B", 0.6, 0.5)), WeightScheme.BALANCED, 2),
        )
        assertEquals(1, report.topK.first().rank)
    }

    @Test
    fun invalidItem_keptWithZeroRank() {
        val host = ChaffgateweightHost()
        val report = host.rank(
            WeightSpec(listOf(item("X", Double.NaN, 1.0)), WeightScheme.BALANCED, 1),
        )
        val invalid = report.allScores.first()
        assertFalse(invalid.valid)
        assertEquals(0, invalid.rank)
    }

    @Test
    fun equalScore_keepsInputOrder() {
        val host = ChaffgateweightHost()
        val report = host.rank(
            WeightSpec(
                listOf(item("P", 0.5, 1.0), item("Q", 0.5, 1.0)),
                WeightScheme.BALANCED,
                2,
            ),
        )
        assertEquals(listOf("P", "Q"), report.allScores.map { it.itemId })
    }

    @Test
    fun schemeMetaMirrorsReportScheme() {
        val host = ChaffgateweightHost()
        host.rank(WeightSpec(listOf(item("A", 0.8, 2.0)), WeightScheme.BALANCED, 1))
        val meta = host.schemeMeta()
        assertEquals("均衡", meta.schemeLabel)
        assertEquals(0.5, meta.grainWeight, 1e-9)
        assertEquals(0.5, meta.effortWeight, 1e-9)
    }

    @Test
    fun topKSummaryCarriesRankAndScores() {
        val host = ChaffgateweightHost()
        host.rank(WeightSpec(listOf(item("A", 0.8, 2.0)), WeightScheme.BALANCED, 1))
        val summary = host.topKSummary().first()
        assertEquals("A", summary.itemId)
        assertEquals(1, summary.rank)
        assertTrue(summary.totalScore > 0.0)
    }

    @Test
    fun statsTallySchemeUsageAndBestScore() {
        val host = ChaffgateweightHost()
        host.rank(WeightSpec(listOf(item("A", 0.8, 2.0)), WeightScheme.BALANCED, 1))
        host.rank(WeightSpec(listOf(item("C", 0.9, 4.0)), WeightScheme.PRIORITY_GRAIN, 1))
        val stats = host.stats()
        assertEquals(2, stats.rankCount)
        assertEquals(1, stats.balancedCount)
        assertEquals(1, stats.priorityCount)
        assertTrue(stats.bestScore > 0.0)
        assertTrue(stats.averageScore > 0.0)
        assertEquals(1, stats.topKSize)
    }

    @Test
    fun dispatchRankReturnsReportAndResetZeroesSchemeCounters() {
        val host = ChaffgateweightHost()
        val report = host.dispatch(ChaffgateweightAction.Rank(
            WeightSpec(listOf(item("A", 0.8, 2.0)), WeightScheme.BALANCED, 1),
        ))
        assertEquals(1, report.validCount)
        host.dispatch(ChaffgateweightAction.Reset)
        val stats = host.stats()
        assertEquals(0, stats.balancedCount)
        assertEquals(0, stats.priorityCount)
    }

    @Test
    fun emptyStatsFallbackZeroScore() {
        val stats = ChaffgateweightStats.Empty
        assertEquals(0.0, stats.bestScore, 1e-9)
        assertEquals(0.0, stats.averageScore, 1e-9)
        assertEquals(0, stats.topKSize)
    }
}
