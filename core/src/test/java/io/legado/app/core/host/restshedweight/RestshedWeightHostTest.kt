package io.legado.app.core.host.restshedweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：覆盖合成顺序、TopK 截取、两段分解、方案切换、并列兜底与非法条目。
 * 口径：待客段按本批最大待客数归一，间距段按 1/(1+间距) 算临近度。
 */
class RestshedWeightHostTest {

    private val host = RestshedWeightHost()

    private fun sampleEntries(): List<RestshedWeightEntry> = listOf(
        RestshedWeightEntry("A", 10, 5.0),
        RestshedWeightEntry("B", 6, 1.0),
        RestshedWeightEntry("C", 8, 2.0)
    )

    @Test
    fun rankingOrdersByCompositeScore() {
        val ranked = host.rankAll(sampleEntries(), WeightScheme.BALANCED)
        val ids = ranked.filter { it.isValid() }.map { it.id }
        assertEquals(listOf("A", "C", "B"), ids)
    }

    @Test
    fun topKSizeIsRespected() {
        val top = host.topK(sampleEntries(), WeightScheme.BALANCED, 2)
        assertEquals(2, top.size)
        assertEquals("A", top[0].id)
    }

    @Test
    fun contributionsSumToTotalScore() {
        val ranked = host.rankAll(sampleEntries(), WeightScheme.BALANCED)
        val a = ranked.first { it.id == "A" }
        assertEquals(a.totalScore, a.guestContrib + a.distanceContrib, 1e-9)
    }

    @Test
    fun guestContribSegmentIsRecordedSeparately() {
        val ranked = host.rankAll(sampleEntries(), WeightScheme.BALANCED)
        val a = ranked.first { it.id == "A" }
        assertTrue(a.guestContrib > 0.0)
        assertEquals(0.6, a.guestContrib, 1e-9)
    }

    @Test
    fun distanceContribSegmentIsRecordedSeparately() {
        val ranked = host.rankAll(sampleEntries(), WeightScheme.BALANCED)
        val b = ranked.first { it.id == "B" }
        assertTrue(b.distanceContrib > 0.0)
    }

    @Test
    fun schemeSwitchChangesGuestSegmentWeight() {
        val balanced = host.rankAll(sampleEntries(), WeightScheme.BALANCED)
        val guestFirst = host.rankAll(sampleEntries(), WeightScheme.GUEST_FIRST)
        val bBalanced = balanced.first { it.id == "B" }
        val bFirst = guestFirst.first { it.id == "B" }
        // 待客优先方案待客权重更高，同一中待客条目待客段贡献应更大
        assertTrue(bFirst.guestContrib > bBalanced.guestContrib)
    }

    @Test
    fun bothSchemesWeightsSumToOne() {
        assertEquals(1.0, host.weightSum(WeightScheme.BALANCED), 1e-9)
        assertEquals(1.0, host.weightSum(WeightScheme.GUEST_FIRST), 1e-9)
    }

    @Test
    fun tieIsBrokenByIdAscending() {
        val entries = listOf(
            RestshedWeightEntry("z", 5, 3.0),
            RestshedWeightEntry("a", 5, 3.0)
        )
        val ranked = host.rankAll(entries, WeightScheme.BALANCED)
        assertEquals("a", ranked[0].id)
        assertEquals("z", ranked[1].id)
    }

    @Test
    fun negativeGuestsEntryIsInvalid() {
        val entries = listOf(RestshedWeightEntry("X", -1, 3.0))
        val ranked = host.rankAll(entries, WeightScheme.BALANCED)
        assertEquals(RestshedWeightRanked.ERROR_ENTRY, ranked[0].errorCode)
        assertEquals(0, ranked[0].rank)
    }

    @Test
    fun blankIdEntryIsInvalid() {
        val entries = listOf(RestshedWeightEntry("  ", 5, 3.0))
        assertTrue(!host.isValidEntry(entries[0]))
    }

    @Test
    fun emptyListRanksWithoutThrow() {
        val ranked = host.rankAll(emptyList(), WeightScheme.BALANCED)
        assertTrue(ranked.isEmpty())
        assertTrue(host.topK(emptyList(), WeightScheme.BALANCED, 3).isEmpty())
    }

    @Test
    fun repeatedRankIsIdempotent() {
        val first = host.rankAll(sampleEntries(), WeightScheme.BALANCED)
        val second = host.rankAll(sampleEntries(), WeightScheme.BALANCED)
        assertEquals(first, second)
    }

    @Test
    fun allZeroGuestsGetsZeroGuestScore() {
        val entries = listOf(
            RestshedWeightEntry("P", 0, 1.0),
            RestshedWeightEntry("Q", 0, 4.0)
        )
        val ranked = host.rankAll(entries, WeightScheme.BALANCED)
        assertTrue(ranked.all { it.guestContrib == 0.0 })
    }

    @Test
    fun CloserDistanceScoresHigherOnDistanceSegment() {
        val entries = listOf(
            RestshedWeightEntry("near", 5, 1.0),
            RestshedWeightEntry("far", 5, 5.0)
        )
        val ranked = host.rankAll(entries, WeightScheme.BALANCED)
        val near = ranked.first { it.id == "near" }
        val far = ranked.first { it.id == "far" }
        assertTrue(near.distanceContrib > far.distanceContrib)
    }

    @Test
    fun invalidEntriesAreExcludedFromTopK() {
        val entries = sampleEntries() + RestshedWeightEntry("bad", -3, 2.0)
        val top = host.topK(entries, WeightScheme.BALANCED, 2)
        assertTrue(top.all { it.isValid() })
        assertEquals(2, top.size)
    }

    @Test
    fun statsSplitGuestDominantAndDistanceDominant() {
        val stats = RestshedWeightStats.summarize(sampleEntries(), host)
        assertEquals(3, stats.validCount)
        assertEquals(0, stats.invalidCount)
        assertTrue(stats.guestDominantCount + stats.distanceDominantCount + stats.tieCount == 3)
    }

    @Test
    fun twoSchemesAgreeOnTopEntry() {
        val stats = RestshedWeightStats.summarize(sampleEntries(), host)
        assertEquals("A", stats.topIdBalanced)
        assertEquals("A", stats.topIdGuestFirst)
        assertTrue(stats.schemeAgree)
    }

    @Test
    fun zeroDistanceYieldsFullCloseness() {
        assertEquals(1.0, host.closeness(0.0), 1e-9)
    }

    @Test
    fun bandThresholdsMatchInclusiveBoundaries() {
        assertEquals("高分", host.scoreBand(0.6))
        assertEquals("中分", host.scoreBand(0.3))
    }

    @Test
    fun `正无穷分数回退无效档不落高分`() {
        assertEquals("无效", host.scoreBand(Double.POSITIVE_INFINITY))
        assertTrue(host.scoreBand(Double.POSITIVE_INFINITY) != "高分")
    }

    @Test
    fun `非数值分数回退无效档不落高分`() {
        assertEquals("无效", host.scoreBand(Double.NaN))
        assertTrue(host.scoreBand(Double.NaN) != "高分")
    }
}
