package io.legado.app.core.host.climbloadweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * climbloadweight 宿主测试。
 * 覆盖：空态、正常排序、方案切换翻转、TopK 截断、贡献分解、除零兜底、
 * 非法入参、幂等、打平稳定次序、分值区间、统计累计。
 */
class ClimbLoadWeightHostTest {

    private val host = ClimbLoadWeightHost()

    private fun cand(id: String, load: Double, usage: Double): LadderCandidate {
        return LadderCandidate(id = id, allowableLoadKg = load, bambooUsageKg = usage, lengthMm = 3000.0, diameterMm = 30.0)
    }

    @Test
    fun emptyList_stateEmpty() {
        val state = host.rank(emptyList(), 3, WeightScheme.Balanced, 1L)
        assertTrue(state is WeightState.Empty)
    }

    @Test
    fun balancedRank_higherLoadFirst() {
        val list = listOf(cand("b", 50.0, 5.0), cand("a", 100.0, 5.0))
        val state = host.rank(list, 2, WeightScheme.Balanced, 1L)
        val entries = (state as WeightState.Ranked).entries
        assertEquals("a", entries[0].id)
        assertEquals(1, entries[0].rank)
    }

    @Test
    fun schemeFlip_balancedPrefersLoad_savingPrefersUsage() {
        // a：高荷载、用料中等；b：低荷载、几乎省竹；c：用料最多，撑起耗竹上限。
        val list = listOf(
            cand("a", 100.0, 3.5),
            cand("b", 20.0, 0.0),
            cand("c", 10.0, 5.0),
        )
        val balanced = host.rank(list, 3, WeightScheme.Balanced, 1L)
        val saving = host.rank(list, 3, WeightScheme.BambooSaving, 1L)
        assertEquals("a", (balanced as WeightState.Ranked).entries[0].id)
        assertEquals("b", (saving as WeightState.Ranked).entries[0].id)
    }

    @Test
    fun topK_truncatesToRequestedSize() {
        val list = listOf(cand("a", 90.0, 2.0), cand("b", 70.0, 3.0), cand("c", 50.0, 4.0))
        val state = host.rank(list, 2, WeightScheme.Balanced, 1L)
        assertEquals(2, (state as WeightState.Ranked).entries.size)
    }

    @Test
    fun sharesSumToOne_whenScoreNonZero() {
        val list = listOf(cand("a", 80.0, 2.0), cand("b", 40.0, 4.0))
        val entries = (host.rank(list, 2, WeightScheme.Balanced, 1L) as WeightState.Ranked).entries
        for (entry in entries) {
            assertEquals(1.0, entry.loadShare + entry.usageShare, 1e-9)
        }
    }

    @Test
    fun allZero_noDivideByZero_sharesAreZero() {
        val list = listOf(cand("a", 0.0, 0.0), cand("b", 0.0, 0.0))
        val entries = (host.rank(list, 2, WeightScheme.Balanced, 1L) as WeightState.Ranked).entries
        for (entry in entries) {
            assertEquals(0.0, entry.score, 1e-9)
            assertEquals(0.0, entry.loadShare, 1e-9)
            assertEquals(0.0, entry.usageShare, 1e-9)
        }
    }

    @Test
    fun negativeLoad_failed() {
        val state = host.rank(listOf(cand("a", -5.0, 2.0)), 1, WeightScheme.Balanced, 1L)
        assertEquals(WeightErrorCode.LOAD_INVALID, (state as WeightState.Failed).code)
    }

    @Test
    fun nanUsage_failed() {
        val state = host.rank(listOf(cand("a", 50.0, Double.NaN)), 1, WeightScheme.Balanced, 1L)
        assertEquals(WeightErrorCode.USAGE_INVALID, (state as WeightState.Failed).code)
    }

    @Test
    fun singleCandidate_rankOne() {
        val entries = (host.rank(listOf(cand("a", 60.0, 3.0)), 1, WeightScheme.Balanced, 1L) as WeightState.Ranked).entries
        assertEquals(1, entries[0].rank)
    }

    @Test
    fun idempotent_sameInputEqualOrder() {
        val list = listOf(cand("a", 70.0, 2.0), cand("b", 90.0, 4.0))
        val first = host.rank(list, 2, WeightScheme.BambooSaving, 1L)
        val second = host.rank(list, 2, WeightScheme.BambooSaving, 1L)
        assertEquals(first, second)
    }

    @Test
    fun topKZero_failed() {
        val state = host.rank(listOf(cand("a", 60.0, 3.0)), 0, WeightScheme.Balanced, 1L)
        assertEquals(WeightErrorCode.TOPK_INVALID, (state as WeightState.Failed).code)
    }

    @Test
    fun tieBreak_stableByIdAscending() {
        val list = listOf(cand("b", 50.0, 2.0), cand("a", 50.0, 2.0))
        val entries = (host.rank(list, 2, WeightScheme.Balanced, 1L) as WeightState.Ranked).entries
        assertEquals("a", entries[0].id)
        assertEquals("b", entries[1].id)
    }

    @Test
    fun scoreLiesInZeroOne() {
        val list = listOf(cand("a", 100.0, 1.0), cand("b", 10.0, 5.0))
        val entries = (host.rank(list, 2, WeightScheme.BambooSaving, 1L) as WeightState.Ranked).entries
        for (entry in entries) {
            assertTrue(entry.score >= 0.0 && entry.score <= 1.0)
        }
    }

    @Test
    fun statsAccumulate_schemeSeparated() {
        val balanced = host.rank(listOf(cand("a", 60.0, 3.0)), 1, WeightScheme.Balanced, 1L)
        val saving = host.rank(listOf(cand("b", 60.0, 2.0)), 1, WeightScheme.BambooSaving, 1L)
        val bad = host.rank(listOf(cand("c", -1.0, 2.0)), 1, WeightScheme.Balanced, 1L)
        var stats = WeightStats.Empty
        stats = WeightStats.accumulate(stats, balanced)
        stats = WeightStats.accumulate(stats, saving)
        stats = WeightStats.accumulate(stats, bad)
        assertEquals(3L, stats.rankings)
        assertEquals(2L, stats.candidatesScored)
        assertEquals(1L, stats.balancedCount)
        assertEquals(1L, stats.savingCount)
        assertEquals(1L, stats.failCount)
    }

    @Test
    fun schemeNoteAndTopRankFlag() {
        val ranked = host.rank(listOf(cand("a", 60.0, 3.0)), 1, WeightScheme.Balanced, 1L)
        val entries = (ranked as WeightState.Ranked).entries
        assertTrue(ranked.schemeNote.contains("均衡"))
        assertTrue(entries[0].isTopRank)
    }

    @Test
    fun gradeAndTiersConcreteValues() {
        val entries = (host.rank(listOf(cand("a", 60.0, 3.0)), 1, WeightScheme.Balanced, 1L)
            as WeightState.Ranked).entries
        assertEquals("中品", entries[0].grade)
        assertEquals("重载", entries[0].loadTier)
        assertEquals("费料", entries[0].usageTier)
    }

    @Test
    fun statsScoreSumTierCountsAndRates() {
        val balanced = host.rank(listOf(cand("a", 60.0, 3.0)), 1, WeightScheme.Balanced, 1L)
        val saving = host.rank(listOf(cand("b", 60.0, 2.0)), 1, WeightScheme.BambooSaving, 1L)
        val bad = host.rank(listOf(cand("c", -1.0, 2.0)), 1, WeightScheme.Balanced, 1L)
        var stats = WeightStats.Empty
        stats = WeightStats.accumulate(stats, balanced)
        stats = WeightStats.accumulate(stats, saving)
        stats = WeightStats.accumulate(stats, bad)
        assertEquals(0.85, stats.totalScoreSum, 1e-9)
        assertEquals(0L, stats.highGradeCount)
        assertEquals(2L, stats.heavyLoadCount)
        assertEquals(0L, stats.savingTierCount)
        assertEquals(2L, stats.topRankCount)
        assertEquals(2.0 / 3.0, WeightStats.schemeCoverage(stats), 1e-9)
        assertEquals(0.425, WeightStats.averageScore(stats), 1e-9)
        assertEquals(0.0, WeightStats.savingTierRate(stats), 1e-9)
        assertEquals(2.0 / 3.0, WeightStats.topRankRate(stats), 1e-9)
    }

    @Test
    fun emptyStateNotCountedAndEmptyStatsZero() {
        var stats = WeightStats.Empty
        stats = WeightStats.accumulate(stats, host.rank(emptyList(), 3, WeightScheme.Balanced, 1L))
        assertEquals(0L, stats.rankings)
        assertEquals(0.0, WeightStats.averageScore(stats), 1e-9)
        assertTrue(WeightStats.Empty.snapshot().candidatesScored == 0L)
    }
}
