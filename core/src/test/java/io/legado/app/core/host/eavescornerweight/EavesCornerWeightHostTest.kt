package io.legado.app.core.host.eavescornerweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** weight 包测试：覆盖双权重折算、TopK 截断、贡献分解、方案切换与非法条目。 */
class EavesCornerWeightHostTest {

    private val host = EavesCornerWeightHost()

    private fun sample(): List<WeightRaw> = listOf(
        WeightRaw("A", 9, 5),
        WeightRaw("B", 1, 1),
        WeightRaw("C", 5, 3)
    )

    @Test
    fun balanced_totalScore_isCorrectForTopEntry() {
        val result = host.rank(sample(), WeightScheme.BALANCED, 3) as WeightResult.Ok
        val top = result.topK.first()
        assertEquals("A", top.id)
        assertEquals(1.0, top.totalScore, 1e-9)
    }

    @Test
    fun decorFirst_weightsAreApplied() {
        val result = host.rank(sample(), WeightScheme.DECOR_FIRST, 3) as WeightResult.Ok
        val top = result.topK.first()
        assertEquals("A", top.id)
        assertEquals(1.0, top.totalScore, 1e-9)
    }

    @Test
    fun topK_returnsRequestedCount() {
        val result = host.rank(sample(), WeightScheme.BALANCED, 2) as WeightResult.Ok
        assertEquals(2, result.topK.size)
    }

    @Test
    fun topK_isSortedDescending() {
        val result = host.rank(sample(), WeightScheme.BALANCED, 3) as WeightResult.Ok
        for (i in 1 until result.topK.size) {
            assertTrue(result.topK[i - 1].totalScore >= result.topK[i].totalScore)
        }
    }

    @Test
    fun segmentShares_sumToOne() {
        val result = host.rank(sample(), WeightScheme.BALANCED, 3) as WeightResult.Ok
        for (entry in result.topK) {
            assertEquals(1.0, entry.bayShare + entry.decorShare, 1e-9)
        }
    }

    @Test
    fun decorFirst_prefersHighDecorationEntry() {
        // D 少间高雕饰，E 多间低雕饰；雕饰优先下 D 应排在 E 之前。
        val raw = listOf(WeightRaw("D", 1, 5), WeightRaw("E", 9, 1))
        val result = host.rank(raw, WeightScheme.DECOR_FIRST, 2) as WeightResult.Ok
        assertEquals("D", result.topK.first().id)
    }

    @Test
    fun balanced_prefersHighBayEntry() {
        // 同一对条目在均衡方案下，多间低雕饰的 E 应排在 D 之前。
        val raw = listOf(WeightRaw("D", 1, 5), WeightRaw("E", 9, 1))
        val result = host.rank(raw, WeightScheme.BALANCED, 2) as WeightResult.Ok
        assertEquals("E", result.topK.first().id)
    }

    @Test
    fun sameScore_entriesOrderedById() {
        val raw = listOf(WeightRaw("z", 3, 2), WeightRaw("a", 3, 2))
        val result = host.rank(raw, WeightScheme.BALANCED, 2) as WeightResult.Ok
        assertEquals("a", result.topK.first().id)
    }

    @Test
    fun invalidBays_markedInvalid_andExcluded() {
        val raw = listOf(WeightRaw("X", 12, 3), WeightRaw("Y", 3, 2))
        val result = host.rank(raw, WeightScheme.BALANCED, 5) as WeightResult.Ok
        assertEquals(1, result.topK.size)
        assertTrue(result.all.first { it.id == "X" }.isValid.not())
    }

    @Test
    fun kGreaterThanSize_returnsAllValid() {
        val result = host.rank(sample(), WeightScheme.BALANCED, 10) as WeightResult.Ok
        assertEquals(3, result.topK.size)
    }

    @Test
    fun kZero_returnsEmptyTopK() {
        val result = host.rank(sample(), WeightScheme.BALANCED, 0) as WeightResult.Ok
        assertTrue(result.topK.isEmpty())
    }

    @Test
    fun blankId_markedInvalid() {
        val raw = listOf(WeightRaw("  ", 3, 2))
        val result = host.rank(raw, WeightScheme.BALANCED, 5) as WeightResult.Ok
        assertTrue(result.all.first().isValid.not())
    }

    @Test
    fun gradeOutOfRange_clampedButInvalid() {
        val raw = listOf(WeightRaw("G", 3, 9))
        val result = host.rank(raw, WeightScheme.BALANCED, 5) as WeightResult.Ok
        val entry = result.all.first()
        assertTrue(entry.isValid.not())
        assertEquals(DecorGrade.REGAL, entry.grade)
    }

    @Test
    fun sameInput_twice_resultsEqual() {
        val first = host.rank(sample(), WeightScheme.BALANCED, 3)
        val second = host.rank(sample(), WeightScheme.BALANCED, 3)
        assertEquals(first, second)
    }

    @Test
    fun result_isNeverNull() {
        assertTrue(host.rank(emptyList(), WeightScheme.BALANCED, 3) != null)
    }

    @Test
    fun stats_reportsTopEntryAndMeans() {
        val result = host.rank(sample(), WeightScheme.BALANCED, 3) as WeightResult.Ok
        val summary = EavesCornerWeightStats().summarize(result.all)
        assertEquals(3, summary.valid)
        assertEquals("A", summary.topEntry?.id)
        assertTrue(summary.meanTotal > 0.0)
    }

    @Test
    fun breakdownCompareSchemeDescriptionAndBalance() {
        val a = WeightRaw("A", 9, 5)
        val bd = host.breakdown(a, WeightScheme.BALANCED)
        assertEquals(1.0, bd.bayScore, 1e-9)
        assertEquals(1.0, bd.decorScore, 1e-9)
        assertEquals(1.0, bd.totalScore, 1e-9)
        val (bal, decor) = host.compareSchemes(a)
        assertEquals(1.0, bal, 1e-9)
        assertEquals(1.0, decor, 1e-9)
        assertTrue(host.schemeDescription(WeightScheme.BALANCED).contains("均衡"))
        assertTrue(host.isSchemeBalanced(WeightScheme.BALANCED))
        assertTrue(host.isSchemeBalanced(WeightScheme.DECOR_FIRST))
    }

    @Test
    fun statsRatioTopIdsAndInvalidBucket() {
        val raw = sample() + listOf(WeightRaw("X", 12, 3))
        val result = host.rank(raw, WeightScheme.BALANCED, 5) as WeightResult.Ok
        val summary = EavesCornerWeightStats().summarize(result.all)
        assertEquals(3, summary.valid)
        assertEquals(1, summary.invalid)
        assertEquals(0.75, summary.validRatio, 1e-9)
        assertEquals(0.25, summary.invalidRatio, 1e-9)
        assertEquals(listOf("A", "C", "B"), summary.top3Ids)
        assertEquals(1, summary.invalidReasons["INVALID_BAYS"])
    }

    @Test
    fun breakdownLowEntryScoreAndSegmentGap() {
        val b = host.breakdown(WeightRaw("B", 1, 1), WeightScheme.BALANCED)
        assertEquals(0.155556, b.totalScore, 1e-6)
        assertTrue(b.segmentGap in 0.0..1.0)
    }
}
