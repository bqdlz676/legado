package io.legado.app.core.host.powderfineweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PowderfineweightHost 单测：覆盖排序口径、TopK 切片、贡献分解、
 * 两套方案切换、NaN/负值/全等工时兜底、幂等与空态汇总。
 */
class PowderfineweightHostTest {

    private val host = PowderfineweightHost()
    private val stats = PowderfineweightStats()

    private val sample = listOf(
        WeightBatch("A", qualifiedRate = 0.9, workMinutes = 30.0),
        WeightBatch("B", qualifiedRate = 0.6, workMinutes = 30.0),
        WeightBatch("C", qualifiedRate = 0.6, workMinutes = 60.0)
    )

    @Test
    fun `空列表排序返回空表且不抛异常`() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertTrue(result.allRanked.isEmpty())
        assertTrue(result.topK.isEmpty())
    }

    @Test
    fun `名次从 1 起始且连续`() {
        val result = host.rank(sample, WeightScheme.BALANCED, 3)
        assertEquals(listOf(1, 2, 3), result.allRanked.map { it.rank })
    }

    @Test
    fun `同工时合格率高者排前`() {
        val result = host.rank(sample, WeightScheme.BALANCED, 3)
        assertEquals("A", result.allRanked.first().batchId)
    }

    @Test
    fun `同合格率工时短者排前`() {
        val result = host.rank(sample, WeightScheme.BALANCED, 3)
        assertEquals("B", result.allRanked[1].batchId)
        assertEquals("C", result.allRanked[2].batchId)
    }

    @Test
    fun `TopK 切片长度等于 K 且取前 K 名`() {
        val result = host.rank(sample, WeightScheme.BALANCED, 2)
        assertEquals(2, result.topK.size)
        assertEquals(result.allRanked.first().batchId, result.topK.first().batchId)
    }

    @Test
    fun `K 不大于零时切片为空`() {
        val result = host.rank(sample, WeightScheme.BALANCED, 0)
        assertTrue(result.topK.isEmpty())
        assertEquals(3, result.allRanked.size)
    }

    @Test
    fun `同分按批次号升序破平`() {
        val tied = listOf(
            WeightBatch("B", qualifiedRate = 0.5, workMinutes = 40.0),
            WeightBatch("A", qualifiedRate = 0.5, workMinutes = 40.0)
        )
        val result = host.rank(tied, WeightScheme.BALANCED, 2)
        assertEquals("A", result.allRanked.first().batchId)
    }

    @Test
    fun `两段加权贡献之和等于综合分`() {
        val result = host.rank(sample, WeightScheme.BALANCED, 3)
        result.allRanked.forEach { row ->
            assertEquals(row.score, row.qualContrib + row.timeContrib, 1e-9)
        }
    }

    @Test
    fun `两段贡献占比之和为一`() {
        val result = host.rank(sample, WeightScheme.FINE_PRIORITY, 3)
        result.allRanked.forEach { row ->
            assertEquals(1.0, row.qualShare + row.timeShare, 1e-9)
        }
    }

    @Test
    fun `合格率 NaN 记零且不抛异常`() {
        val bad = listOf(WeightBatch("X", qualifiedRate = Double.NaN, workMinutes = 20.0))
        val result = host.rank(bad, WeightScheme.BALANCED, 1)
        assertEquals(0.0, result.allRanked.first().qualContrib, 1e-9)
    }

    @Test
    fun `负工时记零且不抛异常`() {
        val bad = listOf(WeightBatch("X", qualifiedRate = 0.8, workMinutes = -15.0))
        val result = host.rank(bad, WeightScheme.BALANCED, 1)
        assertEquals(0.0, result.allRanked.first().timeContrib, 1e-9)
    }

    @Test
    fun `全等工时时工时得分记一由细度决定排序`() {
        val equal = listOf(
            WeightBatch("A", qualifiedRate = 0.7, workMinutes = 40.0),
            WeightBatch("B", qualifiedRate = 0.4, workMinutes = 40.0)
        )
        val result = host.rank(equal, WeightScheme.BALANCED, 2)
        assertEquals("A", result.allRanked.first().batchId)
    }

    @Test
    fun `细度优先方案下高合格率批次反超工时优势批次`() {
        val flip = listOf(
            WeightBatch("X", qualifiedRate = 1.0, workMinutes = 90.0),
            WeightBatch("Y", qualifiedRate = 0.5, workMinutes = 30.0)
        )
        val balanced = host.rank(flip, WeightScheme.BALANCED, 2)
        val fineFirst = host.rank(flip, WeightScheme.FINE_PRIORITY, 2)
        assertEquals("Y", balanced.allRanked.first().batchId)
        assertEquals("X", fineFirst.allRanked.first().batchId)
    }

    @Test
    fun `空结果汇总回全零`() {
        val empty = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        val summary = stats.summarize(empty)
        assertEquals(0, summary.totalCount)
        assertEquals(0.0, summary.meanScore, 1e-9)
    }

    @Test
    fun `低于达标线批次计数正确`() {
        val result = host.rank(sample, WeightScheme.BALANCED, 3)
        val summary = stats.summarize(result, threshold = 0.5)
        assertEquals(1, summary.belowThresholdCount)
    }

    @Test
    fun `两套方案均分对照均有取值`() {
        val means = stats.compareSchemeMeans(sample)
        assertTrue(means.getValue(WeightScheme.BALANCED) > 0.0)
        assertTrue(means.getValue(WeightScheme.FINE_PRIORITY) > 0.0)
    }

    @Test
    fun `空批次方案对照均分记零`() {
        val means = stats.compareSchemeMeans(emptyList())
        assertEquals(0.0, means.getValue(WeightScheme.BALANCED), 1e-9)
        assertEquals(0.0, means.getValue(WeightScheme.FINE_PRIORITY), 1e-9)
    }

    @Test
    fun `同一输入两次排序名次幂等一致`() {
        val first = host.rank(sample, WeightScheme.BALANCED, 3)
        val second = host.rank(sample, WeightScheme.BALANCED, 3)
        assertEquals(first.allRanked.map { it.batchId }, second.allRanked.map { it.batchId })
    }

    @Test
    fun `极大工时归一化后工时得分最低`() {
        val heavy = listOf(
            WeightBatch("A", qualifiedRate = 0.8, workMinutes = 10.0),
            WeightBatch("B", qualifiedRate = 0.8, workMinutes = 10000.0)
        )
        val result = host.rank(heavy, WeightScheme.BALANCED, 2)
        val b = host.findByBatchId(result, "B")
        assertEquals(0.0, b?.timeContrib ?: -1.0, 1e-9)
    }

    @Test
    fun `细度贡献占比口径落在零到一之间`() {
        val result = host.rank(sample, WeightScheme.FINE_PRIORITY, 3)
        val share = stats.qualContributionShare(result)
        assertTrue(share >= 0.0 && share <= 1.0)
    }

    @Test
    fun `tier threshold tie scheme`() {
        val result = host.rank(sample, WeightScheme.BALANCED, 3)
        assertEquals(RankTier.A, host.tierOf(0.95))
        // A 区间下限 0.80 为闭区间（PowderfineweightHost.kt L94 `>= TIER_A_MIN`），0.80 归 A。
        assertEquals(RankTier.A, host.tierOf(0.80))
        assertEquals(RankTier.C, host.tierOf(0.50))
        assertEquals(RankTier.D, host.tierOf(0.30))

        assertEquals(listOf("A", "B"), host.filterByThreshold(result, 0.5).map { it.batchId })
        assertEquals("A", host.bestBatch(result)?.batchId)
        assertTrue(host.tieGroups(result).isNotEmpty())
        assertEquals(Pair(0.5, 0.5), host.schemeWeights(WeightScheme.BALANCED))
        assertTrue(host.schemeLabel(WeightScheme.BALANCED).contains("均衡"))
    }

    @Test
    fun `averages breakdown`() {
        assertEquals(0.7, host.averageQualifiedRate(sample), 1e-9)
        assertEquals(40.0, host.averageWorkMinutes(sample), 1e-9)
        assertEquals(0.6, host.minQualifiedRate(sample), 1e-9)
        assertEquals(60.0, host.maxWorkMinutes(sample), 1e-9)
        assertEquals(0.0, host.averageQualifiedRate(emptyList()), 1e-9)

        val result = host.rank(sample, WeightScheme.BALANCED, 3)
        assertTrue(host.breakdownText(result.allRanked.first()).contains("A"))
    }
}
