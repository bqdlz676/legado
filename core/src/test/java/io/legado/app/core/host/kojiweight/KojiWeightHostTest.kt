package io.legado.app.core.host.kojiweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：两套方案正例、TopK 截断、贡献分解、边界（空/零/NaN/负值）、幂等、空态齐套。
 * 数值口径写死在断言里：权重常数调整必须同步复核这些排序结果。
 */
class KojiWeightHostTest {

    private val host = KojiWeightHost()

    private fun sampleRecords(): List<BatchRecord> {
        return listOf(
            BatchRecord("A", 0.8, 30L),
            BatchRecord("B", 0.5, 60L),
            BatchRecord("C", 0.95, 5L)
        )
    }

    @Test
    fun balancedOrder_bestCombinedRanksFirst() {
        val result = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        assertEquals(WeightErrorCode.OK, result.errorCode)
        assertEquals("B", result.all[0].batchId)
        assertEquals(1, result.all[0].rank)
    }

    @Test
    fun yieldFirstScheme_reordersTowardYield() {
        val balanced = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val yieldFirst = host.rank(sampleRecords(), WeightScheme.YIELD_FIRST, 3)
        assertEquals("B", balanced.all[0].batchId)
        assertEquals("A", yieldFirst.all[0].batchId)
    }

    @Test
    fun topK_limitsEntries() {
        val result = host.rank(sampleRecords(), WeightScheme.BALANCED, 2)
        assertEquals(2, result.topK.size)
        assertEquals(result.all.size, 3)
    }

    @Test
    fun sharesSumToOne() {
        val result = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        for (entry in result.all) {
            assertEquals(1.0, entry.yieldShare + entry.agingShare, 1e-9)
            assertTrue(entry.yieldShare in 0.0..1.0)
            assertTrue(entry.agingShare in 0.0..1.0)
        }
    }

    @Test
    fun ranking_isIdempotent() {
        val first = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val second = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        assertEquals(first, second)
    }

    @Test
    fun emptyRecords_returnsEmptyNoThrow() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(WeightErrorCode.EMPTY_INPUT, result.errorCode)
        assertTrue(result.all.isEmpty())
        assertTrue(result.topK.isEmpty())
    }

    @Test
    fun kZero_topKEmpty() {
        val result = host.rank(sampleRecords(), WeightScheme.BALANCED, 0)
        assertTrue(result.topK.isEmpty())
        assertEquals(3, result.all.size)
    }

    @Test
    fun kGreaterThanSize_topKAll() {
        val result = host.rank(sampleRecords(), WeightScheme.BALANCED, 99)
        assertEquals(3, result.topK.size)
    }

    @Test
    fun allAgingZero_normalizesWithoutDivision() {
        val records = listOf(BatchRecord("X", 0.6, 0L), BatchRecord("Y", 0.4, 0L))
        val result = host.rank(records, WeightScheme.BALANCED, 2)
        assertEquals(2, result.all.size)
        assertTrue(result.all.all { it.totalScore.isFinite() })
    }

    @Test
    fun nanYield_neutralizedToZero() {
        val records = listOf(BatchRecord("X", Double.NaN, 10L))
        val result = host.rank(records, WeightScheme.BALANCED, 1)
        assertEquals(0.0, result.all[0].yieldSegment, 1e-9)
    }

    @Test
    fun negativeYield_clampedToZero() {
        val records = listOf(BatchRecord("X", -0.2, 10L))
        val result = host.rank(records, WeightScheme.BALANCED, 1)
        assertEquals(0.0, result.all[0].yieldSegment, 1e-9)
    }

    @Test
    fun negativeAging_clampedToZero() {
        val records = listOf(BatchRecord("X", 0.6, -5L))
        val result = host.rank(records, WeightScheme.BALANCED, 1)
        assertEquals(0.0, result.all[0].agingSegment, 1e-9)
    }

    @Test
    fun tieBreak_byBatchIdAsc() {
        val records = listOf(BatchRecord("Y", 0.5, 10L), BatchRecord("X", 0.5, 10L))
        val result = host.rank(records, WeightScheme.BALANCED, 2)
        assertEquals("X", result.all[0].batchId)
        assertEquals("Y", result.all[1].batchId)
    }

    @Test
    fun singleRecord_normalizedRankOne() {
        val result = host.rank(listOf(BatchRecord("S", 0.7, 12L)), WeightScheme.YIELD_FIRST, 1)
        assertEquals(1, result.all[0].rank)
        assertEquals("S", result.topK[0].batchId)
    }

    @Test
    fun statsEmpty_isAllZero() {
        assertEquals(0, KojiWeightStats.Empty.rankedCount)
        assertEquals(0, KojiWeightStats.Empty.balancedCount)
        assertEquals(0, KojiWeightStats.Empty.yieldFirstCount)
        assertEquals(0.0, KojiWeightStats.Empty.avgScore, 1e-9)
    }

    @Test
    fun statsApply_countsBothSchemes() {
        val balanced = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        val yieldFirst = host.rank(sampleRecords(), WeightScheme.YIELD_FIRST, 3)
        val stats = KojiWeightStats.Empty.apply(balanced).apply(yieldFirst)
        assertEquals(6, stats.rankedCount)
        assertEquals(3, stats.balancedCount)
        assertEquals(3, stats.yieldFirstCount)
    }

    @Test
    fun compareSchemes_detectsOrderChange() {
        val comparison = host.compareSchemes(sampleRecords(), 3)
        assertTrue(comparison.orderChanged)
        assertEquals("A", comparison.topBatch)
    }

    @Test
    fun segmentRanks_filledForEntries() {
        val result = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        for (entry in result.all) {
            assertTrue(entry.yieldRank >= 1)
            assertTrue(entry.agingRank >= 1)
        }
    }

    @Test
    fun percentile_inUnitRange() {
        val result = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        for (entry in result.all) {
            assertTrue(entry.scorePercentile in 0.0..1.0)
        }
        assertEquals(1.0, result.all[0].scorePercentile, 1e-9)
    }

    @Test
    fun invalidCount_countsNaNAndNegativeAging() {
        val records = listOf(
            BatchRecord("X", Double.NaN, 10L),
            BatchRecord("Y", 0.5, -5L)
        )
        val result = host.rank(records, WeightScheme.BALANCED, 2)
        assertEquals(2, result.invalidCount)
    }

    @Test
    fun rankBy_yieldSegmentOrdersByYield() {
        val entries = host.rankBy(sampleRecords(), WeightScheme.BALANCED, SortField.YIELD_SEGMENT, 3)
        assertEquals("C", entries[0].batchId)
    }

    @Test
    fun segmentReport_coversAllRecords() {
        val report = host.segmentReport(sampleRecords())
        assertEquals(3, report.size)
    }

    @Test
    fun rankBy_agingSegmentOrdersByAging() {
        val entries = host.rankBy(sampleRecords(), WeightScheme.BALANCED, SortField.AGING_SEGMENT, 3)
        assertEquals("B", entries[0].batchId)
    }

    @Test
    fun yieldRateOverOne_clampedToOne() {
        val records = listOf(BatchRecord("X", 1.5, 10L))
        val result = host.rank(records, WeightScheme.BALANCED, 1)
        assertEquals(0.5, result.all[0].yieldSegment, 1e-9)
    }

    @Test
    fun segmentReport_emptyRecordsReturnsEmpty() {
        assertTrue(host.segmentReport(emptyList()).isEmpty())
    }

    @Test
    fun statsSingleRecord_avgEqualsTotalScore() {
        val result = host.rank(listOf(BatchRecord("S", 0.7, 12L)), WeightScheme.BALANCED, 1)
        val stats = KojiWeightStats.Empty.apply(result)
        assertEquals(0.85, stats.avgScore, 1e-9)
    }

    @Test
    fun statsApply_keepsInvalidCount() {
        val records = listOf(BatchRecord("X", Double.NaN, 10L))
        val result = host.rank(records, WeightScheme.BALANCED, 1)
        val stats = KojiWeightStats.Empty.apply(result)
        assertEquals(1, stats.invalidCount)
    }

    @Test
    fun rankBy_totalMatchesRankOrder() {
        val byTotal = host.rankBy(sampleRecords(), WeightScheme.BALANCED, SortField.TOTAL, 3)
        val rank = host.rank(sampleRecords(), WeightScheme.BALANCED, 3)
        assertEquals(rank.all.map { it.batchId }, byTotal.map { it.batchId })
    }

    @Test
    fun schemeName_labelsBothSchemes() {
        assertEquals("均衡", host.schemeName(WeightScheme.BALANCED))
        assertEquals("出品优先", host.schemeName(WeightScheme.YIELD_FIRST))
    }

    @Test
    fun segmentReportFlagsAgingLeader() {
        val report = host.segmentReport(sampleRecords())
        val b = report.first { it.batchId == "B" }
        assertTrue(b.agingLead)
    }

    @Test
    fun zeroScoreEntriesSplitSharesEvenly() {
        val records = listOf(BatchRecord("X", 0.0, 0L), BatchRecord("Y", 0.0, 0L))
        val result = host.rank(records, WeightScheme.BALANCED, 2)
        assertEquals(0.5, result.all[0].yieldShare, 1e-9)
        assertEquals(0.5, result.all[0].agingShare, 1e-9)
    }

    // 出品率 +Inf 属非有限脏值：归一兜底为零出品段，不被钳成满格抬高名次，并计入无效计数。
    @Test
    fun infiniteYield_neutralizedToZeroAndCountedInvalid() {
        val records = listOf(BatchRecord("X", Double.POSITIVE_INFINITY, 10L))
        val result = host.rank(records, WeightScheme.BALANCED, 1)
        assertEquals(0.0, result.all[0].yieldSegment, 1e-9)
        assertEquals(1, result.invalidCount)
    }
}
