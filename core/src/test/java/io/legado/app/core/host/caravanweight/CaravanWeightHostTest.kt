package io.legado.app.core.host.caravanweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// 双权重包测试：正例 / 边界（0、1、极大、NaN）/ 非法入参 / 幂等 / 空态 / 平票归属齐备。
// 断言均给固定次序或确定区间，不用仅 assertNotNull 的占位断言。

class CaravanWeightHostTest {

    // 三批样本：A 茶多马少，B 马多茶少，C 茶最多马最少；两套方案次序应发生换位。
    private fun samples(): List<TradeBatch> = listOf(
        TradeBatch("A", 100.0, 2.0),
        TradeBatch("B", 50.0, 8.0),
        TradeBatch("C", 200.0, 1.0),
    )

    @Test
    fun balancedOrder() {
        // 均衡口径下 B 凭马匹当量居首，C 次之，A 末位。
        val r = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 10)
        assertEquals(listOf("B", "C", "A"), r.top.map { it.id })
        assertEquals(WeightMark.PLAIN, r.mark)
    }

    @Test
    fun teaFirstOrder() {
        // 茶量优先口径下 C 凭茶量居首，次序相对均衡方案发生换位。
        val r = CaravanWeightHost.rank(samples(), WeightScheme.TEA_FIRST, 10)
        assertEquals(listOf("C", "B", "A"), r.top.map { it.id })
    }

    @Test
    fun topKTruncation() {
        // k=2 只取前两名；截断标志为真，有效批数仍保留全量。
        val r = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 2)
        assertEquals(2, r.top.size)
        assertTrue(CaravanWeightHost.isTruncated(r))
        assertEquals(3, r.validCount)
    }

    @Test
    fun sharesSumToOne() {
        // 得分大于 0 的批次，茶量段与马匹段占比之和为 1，分解闭合。
        val r = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 10)
        for (score in r.top) {
            assertEquals(1.0, score.teaShare + score.horseShare, 1e-9)
        }
    }

    @Test
    fun teaFirstShareLeaning() {
        // 茶量优先方案下，茶量最高的 C 其茶量段占比应过半。
        val r = CaravanWeightHost.rank(samples(), WeightScheme.TEA_FIRST, 10)
        val c = r.top.first { it.id == "C" }
        assertTrue(c.teaShare > 0.5)
    }

    @Test
    fun emptyListEmptyMark() {
        // 空列表属未录入，标 EMPTY，不抛异常，不出 null。
        val r = CaravanWeightHost.rank(emptyList(), WeightScheme.BALANCED, 10)
        assertEquals(WeightMark.EMPTY, r.mark)
        assertEquals(0, r.top.size)
        assertEquals(0, r.validCount)
    }

    @Test
    fun allZeroEmptyMark() {
        // 录入全零量：无实质交易量，标 EMPTY，两段占比回 0，不做 0/0。
        val zeros = listOf(TradeBatch("Z1", 0.0, 0.0), TradeBatch("Z2", 0.0, 0.0))
        val r = CaravanWeightHost.rank(zeros, WeightScheme.BALANCED, 10)
        assertEquals(WeightMark.EMPTY, r.mark)
        assertEquals(0.0, r.top.first().teaShare, 1e-9)
        assertEquals(0.0, r.top.first().horseShare, 1e-9)
    }

    @Test
    fun negativeHorseExcluded() {
        // 负当量批次剔除出排序，计入 invalidCount，不进归一化分母。
        val bad = listOf(TradeBatch("A", 100.0, -2.0), TradeBatch("B", 50.0, 8.0))
        val r = CaravanWeightHost.rank(bad, WeightScheme.BALANCED, 10)
        assertEquals(1, r.invalidCount)
        assertEquals(1, r.validCount)
        assertEquals("B", r.top.first().id)
    }

    @Test
    fun nanTeaExcluded() {
        // NaN 茶量无法归一，剔除并计数；其余批次照常排序。
        val bad = listOf(TradeBatch("A", Double.NaN, 2.0), TradeBatch("B", 50.0, 8.0))
        val r = CaravanWeightHost.rank(bad, WeightScheme.TEA_FIRST, 10)
        assertEquals(1, r.invalidCount)
        assertEquals("B", r.top.first().id)
    }

    @Test
    fun allInvalidMarkInvalid() {
        // 有录入但全被剔除，标 INVALID，回执仍为确定对象。
        val bad = listOf(TradeBatch("A", -1.0, 2.0), TradeBatch("B", 50.0, Double.NaN))
        val r = CaravanWeightHost.rank(bad, WeightScheme.BALANCED, 10)
        assertEquals(WeightMark.INVALID, r.mark)
        assertEquals(2, r.invalidCount)
    }

    @Test
    fun kZeroEmptyTop() {
        // k 不大于 0 取空列；有效批数仍保留，供上层区分“没要榜”与“没数据”。
        val r = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 0)
        assertEquals(0, r.top.size)
        assertEquals(3, r.validCount)
    }

    @Test
    fun kGreaterThanSizeAll() {
        // k 超过批数取全部，不截断、不越界下标。
        val r = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 99)
        assertEquals(3, r.top.size)
        assertTrue(!CaravanWeightHost.isTruncated(r))
    }

    @Test
    fun tieBrokenByIdAsc() {
        // 两批得分相同时按编号升序打破平票，次序确定可复现。
        val tied = listOf(TradeBatch("B", 100.0, 2.0), TradeBatch("A", 100.0, 2.0))
        val r = CaravanWeightHost.rank(tied, WeightScheme.BALANCED, 10)
        assertEquals(listOf("A", "B"), r.top.map { it.id })
    }

    @Test
    fun schemeSwitchChangesHead() {
        // 同一批样本切方案，居首批次发生换位；两套权重互不污染。
        val balanced = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 10)
        val teaFirst = CaravanWeightHost.rank(samples(), WeightScheme.TEA_FIRST, 10)
        assertTrue(balanced.top.first().id != teaFirst.top.first().id)
    }

    @Test
    fun rankIdempotent() {
        // 同批同方案两次排序，次序与得分逐字段一致。
        val a = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 2)
        val b = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 2)
        assertEquals(a.top.map { it.id }, b.top.map { it.id })
        assertEquals(a.top.first().score, b.top.first().score, 1e-12)
    }

    @Test
    fun schemeSpecWeightsFixed() {
        // 两套方案系数固定，供测试逐字对账。
        val bal = CaravanWeightHost.schemeSpec(WeightScheme.BALANCED)
        val tea = CaravanWeightHost.schemeSpec(WeightScheme.TEA_FIRST)
        assertEquals(0.5, bal.teaWeight, 1e-12)
        assertEquals(0.5, bal.horseWeight, 1e-12)
        assertEquals(0.7, tea.teaWeight, 1e-12)
        assertEquals(0.3, tea.horseWeight, 1e-12)
    }

    @Test
    fun statsSnapshotBuckets() {
        // 两条回执分入两方案桶；PLAIN 与 EMPTY 分别入账，TopK 条数累计。
        val rec = CaravanWeightStatsRecorder()
        rec.record(CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 2))
        rec.record(CaravanWeightHost.rank(emptyList(), WeightScheme.TEA_FIRST, 10))
        val s = rec.snapshot()
        assertEquals(2, s.rounds)
        assertEquals(1, s.balancedCount)
        assertEquals(1, s.teaFirstCount)
        assertEquals(1, s.emptyCount)
        assertEquals(2, s.topKCount)
        assertEquals(s.rounds, s.schemeTotal())
    }

    @Test
    fun rankedEntriesStartAtOne() {
        // 名次从 1 起编号，与排序次序一致；空榜不出占位名次。
        val r = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 2)
        val entries = CaravanWeightHost.rankedEntries(r)
        assertEquals(1, entries.first().rank)
        assertEquals(2, entries.last().rank)
    }

    @Test
    fun shareRowsMatchTop() {
        val r = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 10)
        val rows = CaravanWeightHost.shareRows(r)
        assertEquals(r.top.size, rows.size)
        assertEquals(r.top.first().id, rows.first().id)
    }

    @Test
    fun topAndAverageScore() {
        val r = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 10)
        assertTrue(CaravanWeightHost.topScore(r) > 0.0)
        assertTrue(CaravanWeightHost.averageScore(r) > 0.0)
        val empty = CaravanWeightHost.rank(emptyList(), WeightScheme.BALANCED, 10)
        assertEquals(0.0, CaravanWeightHost.topScore(empty), 1e-12)
        assertEquals(0.0, CaravanWeightHost.averageScore(empty), 1e-12)
    }

    @Test
    fun rankOfLookup() {
        val r = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 10)
        assertEquals(1, CaravanWeightHost.rankOf("B", r))
        assertEquals(-1, CaravanWeightHost.rankOf("Z", r))
    }

    @Test
    fun compareSchemesSwapped() {
        // 样本在两套方案下居首不同，对照结论 swapped 为真。
        val cmp = CaravanWeightHost.compareSchemes(samples(), 10)
        assertTrue(cmp.swapped)
        assertEquals("B", cmp.headA)
        assertEquals("C", cmp.headB)
    }

    @Test
    fun validBatchesDroppedBad() {
        val bad = listOf(TradeBatch("A", -1.0, 2.0), TradeBatch("B", 50.0, 8.0))
        assertEquals(1, CaravanWeightHost.validBatches(bad).size)
    }

    @Test
    fun describeRowFixedLabel() {
        val r = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 10)
        val row = CaravanWeightHost.shareRows(r).first()
        assertTrue(CaravanWeightHost.describeRow(row).contains(row.id))
    }

    @Test
    fun statsAverageTopK() {
        val rec = CaravanWeightStatsRecorder()
        rec.record(CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 2))
        val s = rec.snapshot()
        assertEquals(2.0, s.averageTopK(), 1e-12)
        assertEquals(1, s.balancedRounds())
    }

    @Test
    fun describeAndSummarize() {
        val r = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 10)
        val text = CaravanWeightHost.describe(r.top.first())
        assertTrue(text.contains(r.top.first().id))
        assertTrue(CaravanWeightHost.summarize(r).contains(CaravanWeightHost.schemeLabel(r.scheme)))
    }

    @Test
    fun `scheme weights count and labels fixed`() {
        assertEquals(0.5 to 0.5, CaravanWeightHost.schemeWeights(WeightScheme.BALANCED))
        assertEquals(0.7 to 0.3, CaravanWeightHost.schemeWeights(WeightScheme.TEA_FIRST))
        assertEquals(2, CaravanWeightHost.schemeCount())
        assertEquals(listOf("均衡", "茶量优先"), CaravanWeightHost.schemeLabels())
    }

    @Test
    fun `top size empty report leading id`() {
        val r = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 10)
        assertEquals(3, CaravanWeightHost.topSize(r))
        assertFalse(CaravanWeightHost.isEmptyReport(r))
        assertEquals("B", CaravanWeightHost.leadingId(r))
        val empty = CaravanWeightHost.rank(emptyList(), WeightScheme.BALANCED, 10)
        assertTrue(CaravanWeightHost.isEmptyReport(empty))
        assertEquals("", CaravanWeightHost.leadingId(empty))
    }

    @Test
    fun `batch validity finite and non negative`() {
        assertTrue(CaravanWeightHost.isValidBatch(TradeBatch("B", 50.0, 8.0)))
        assertFalse(CaravanWeightHost.isValidBatch(TradeBatch("A", -1.0, 2.0)))
        assertFalse(CaravanWeightHost.isValidBatch(TradeBatch("A", Double.NaN, 2.0)))
    }

    @Test
    fun `filter valid counts dropped and sums`() {
        val bad = listOf(TradeBatch("A", -1.0, 2.0), TradeBatch("B", 50.0, 8.0))
        val (kept, dropped) = CaravanWeightHost.filterValid(bad)
        assertEquals(1, dropped)
        assertEquals(1, kept.size)
        assertEquals(50.0, CaravanWeightHost.sumTea(kept), 1e-9)
        assertEquals(8.0, CaravanWeightHost.sumHorse(kept), 1e-9)
    }

    @Test
    fun `share row carries normalized parts`() {
        val r = CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 10)
        val row = CaravanWeightHost.shareRows(r).first { it.id == "B" }
        assertEquals(50.0 / 350.0, row.teaNorm, 1e-9)
        assertEquals(8.0 / 11.0, row.horseNorm, 1e-9)
    }

    @Test
    fun `recorder usable rounds and bucket getters`() {
        val rec = CaravanWeightStatsRecorder()
        rec.record(CaravanWeightHost.rank(samples(), WeightScheme.BALANCED, 2))
        rec.record(CaravanWeightHost.rank(emptyList(), WeightScheme.TEA_FIRST, 10))
        val s = rec.snapshot()
        assertEquals(2, s.usableRounds())
        assertEquals(0, s.invalidRounds())
        assertEquals(1, s.emptyRounds())
        assertTrue(s.summarize().contains("轮次 2"))
    }

    @Test
    fun `infinite batch rejected as invalid`() {
        assertFalse(CaravanWeightHost.isValidBatch(TradeBatch("A", 100.0, Double.POSITIVE_INFINITY)))
    }

    @Test
    fun `empty batch sums fall back to zero`() {
        assertEquals(0.0, CaravanWeightHost.sumTea(emptyList()), 1e-12)
        assertEquals(0.0, CaravanWeightHost.sumHorse(emptyList()), 1e-12)
    }

    @Test
    fun `scheme labels fixed`() {
        assertEquals("均衡", CaravanWeightHost.schemeLabel(WeightScheme.BALANCED))
        assertEquals("茶量优先", CaravanWeightHost.schemeLabel(WeightScheme.TEA_FIRST))
    }

    @Test
    fun `single batch score from normalized parts`() {
        val score = CaravanWeightHost.scoreBatch(
            TradeBatch("B", 50.0, 8.0), 350.0, 11.0, WeightScheme.BALANCED
        )
        assertEquals(67.0 / 154.0, score.score, 1e-9)
    }

    @Test
    fun `scheme comparison empty board heads blank`() {
        val cmp = CaravanWeightHost.compareSchemes(emptyList(), 10)
        assertEquals("", cmp.headA)
        assertEquals("", cmp.headB)
        assertFalse(cmp.swapped)
    }

    @Test
    fun `stats empty baseline zeroed`() {
        assertEquals(0, CaravanWeightStats.Empty.rounds)
        assertEquals(0, CaravanWeightStats.Empty.invalidCount)
    }
}
