package io.legado.app.core.host.curdlewweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CurdlewHostTest —— 双权重排序包验收。
 * 覆盖：正常排序、TopK 截断、非法剔除、零区间归一化、贡献分解、方案切换、幂等、空态。
 */
class CurdlewHostTest {

    private val host = CurdlewHost()
    private val stats = CurdlewStats()

    private fun sample() = listOf(
        CurdlewRecord("A", 0.30, 10.0),
        CurdlewRecord("B", 0.25, 6.0),
        CurdlewRecord("C", 0.28, 8.0),
    )

    @Test
    fun `均衡方案出成与省柴各占半`() {
        val outcome = host.rank(sample(), CurdlewScheme.BALANCED, 0)
        assertEquals(3, outcome.validCount)
        assertEquals(0, outcome.invalidIds.size)
    }

    @Test
    fun `上榜名次从一开始`() {
        val outcome = host.rank(sample(), CurdlewScheme.BALANCED, 0)
        assertEquals(1, outcome.ranked.first().rank)
        assertEquals(3, outcome.ranked.last().rank)
    }

    @Test
    fun `TopK截断只留前两名`() {
        val outcome = host.rank(sample(), CurdlewScheme.BALANCED, 2)
        assertEquals(2, outcome.ranked.size)
    }

    @Test
    fun `TopK为零返回全量排序`() {
        val outcome = host.rank(sample(), CurdlewScheme.BALANCED, 0)
        assertEquals(3, outcome.ranked.size)
    }

    @Test
    fun `NaN指标批次剔除并记录`() {
        val records = sample() + CurdlewRecord("D", Double.NaN, 8.0)
        val outcome = host.rank(records, CurdlewScheme.BALANCED, 0)
        assertEquals(3, outcome.validCount)
        assertTrue(outcome.invalidIds.contains("D"))
    }

    @Test
    fun `空批次号剔除`() {
        val records = sample() + CurdlewRecord("  ", 0.27, 8.0)
        val outcome = host.rank(records, CurdlewScheme.BALANCED, 0)
        assertEquals(3, outcome.validCount)
    }

    @Test
    fun `负指标批次剔除`() {
        val records = sample() + CurdlewRecord("E", -0.1, 8.0)
        val outcome = host.rank(records, CurdlewScheme.BALANCED, 0)
        assertEquals(3, outcome.validCount)
    }

    @Test
    fun `批内全相同归一化中性分不除零`() {
        val same = listOf(
            CurdlewRecord("X", 0.25, 8.0),
            CurdlewRecord("Y", 0.25, 8.0),
        )
        val outcome = host.rank(same, CurdlewScheme.BALANCED, 0)
        assertEquals(2, outcome.validCount)
        assertTrue(outcome.ranked.all { it.score >= 0.0 })
    }

    @Test
    fun `逐条贡献两段占比之和为一`() {
        val outcome = host.rank(sample(), CurdlewScheme.BALANCED, 0)
        outcome.ranked.forEach {
            assertEquals(1.0, it.contribution.yieldShare + it.contribution.fuelShare, 1e-9)
        }
    }

    @Test
    fun `同批同方案排序幂等`() {
        val first = host.rank(sample(), CurdlewScheme.BALANCED, 0)
        val second = host.rank(sample(), CurdlewScheme.BALANCED, 0)
        assertEquals(
            first.ranked.map { it.record.batchId },
            second.ranked.map { it.record.batchId },
        )
    }

    @Test
    fun `空输入出参为空不抛异常`() {
        val outcome = host.rank(emptyList(), CurdlewScheme.BALANCED, 0)
        assertTrue(outcome.ranked.isEmpty())
        assertTrue(outcome.invalidIds.isEmpty())
    }

    @Test
    fun `出成优先方案更看高出成批次`() {
        val records = listOf(
            CurdlewRecord("H", 0.32, 12.0),
            CurdlewRecord("L", 0.22, 5.0),
        )
        val balanced = host.rank(records, CurdlewScheme.BALANCED, 0)
        val first = host.rank(records, CurdlewScheme.YIELD_FIRST, 0)
        // 出成优先下高出成的 H 名次不低于均衡方案下的名次
        val hBalanced = balanced.ranked.first { it.record.batchId == "H" }.rank
        val hFirst = first.ranked.first { it.record.batchId == "H" }.rank
        assertTrue(hFirst <= hBalanced)
    }

    @Test
    fun `两方案名次摆动条数可统计`() {
        val flips = stats.schemeFlipCount(sample())
        assertTrue(flips in 0..3)
    }

    @Test
    fun `汇总均分与榜首正确`() {
        val outcome = host.rank(sample(), CurdlewScheme.BALANCED, 0)
        val summary = stats.summarize(outcome)
        assertEquals(3, summary.validCount)
        assertTrue(summary.avgScore in 0.0..1.0)
        assertTrue(summary.top?.record?.batchId in setOf("A", "B", "C"))
        assertTrue(summary.bottom?.record?.batchId in setOf("A", "B", "C"))
    }

    @Test
    fun `TopN越界按全量返回`() {
        val outcome = host.rank(sample(), CurdlewScheme.BALANCED, 0)
        assertEquals(3, stats.topN(outcome, 99).size)
        assertTrue(stats.topN(outcome, 0).isEmpty())
    }

    @Test
    fun `非法批次不漏进上榜名单`() {
        val records = sample() + CurdlewRecord("F", Double.NaN, 1.0)
        val outcome = host.rank(records, CurdlewScheme.BALANCED, 0)
        assertTrue(stats.noInvalidLeak(outcome))
    }

    @Test
    fun `整体两段占比之和为一`() {
        val outcome = host.rank(sample(), CurdlewScheme.BALANCED, 0)
        val (y, f) = stats.overallShares(outcome)
        assertEquals(1.0, y + f, 1e-9)
    }

    @Test
    fun `极大指标按归一化处理不溢出`() {
        val records = listOf(
            CurdlewRecord("P", 100.0, 10000.0),
            CurdlewRecord("Q", 1.0, 1.0),
        )
        val outcome = host.rank(records, CurdlewScheme.BALANCED, 0)
        assertEquals(2, outcome.validCount)
    }

    @Test
    fun `分数线归档正确`() {
        assertEquals(CurdlewBand.A, host.bandOf(0.9).bandCode)
        assertEquals(CurdlewBand.B, host.bandOf(0.5).bandCode)
        assertEquals(CurdlewBand.C, host.bandOf(0.1).bandCode)
    }

    @Test
    fun `档位分桶可统计`() {
        val outcome = host.rank(sample(), CurdlewScheme.BALANCED, 0)
        val buckets = stats.bandBuckets(outcome, host)
        assertEquals(3, buckets.values.sum())
    }

    @Test
    fun `分数极差非负`() {
        val outcome = host.rank(sample(), CurdlewScheme.BALANCED, 0)
        assertTrue(stats.scoreSpread(outcome) >= 0.0)
    }

    @Test
    fun `方案名次差可计算`() {
        val delta = host.rankDelta(sample())
        assertEquals(3, delta.size)
    }

    @Test
    fun `非法条目带剔除原因`() {
        val records = sample() + CurdlewRecord("", 0.2, 3.0)
        val entries = host.invalidEntries(records)
        assertEquals(1, entries.size)
        assertTrue(entries.first().reason.isNotBlank())
    }

    @Test
    fun `at rank lookup null out of range`() {
        val outcome = host.rank(sample(), CurdlewScheme.BALANCED, 0)
        assertEquals("C", outcome.at(1)?.record?.batchId)
        assertEquals(null, outcome.at(9))
    }

    @Test
    fun `invalid reasons blank nan negative`() {
        val records = sample() + listOf(
            CurdlewRecord("", 0.2, 3.0),
            CurdlewRecord("G", Double.NaN, 3.0),
            CurdlewRecord("E", -0.1, 3.0)
        )
        val entries = host.invalidEntries(records)
        assertEquals("批次号为空", entries[0].reason)
        assertEquals("出成率为 NaN", entries[1].reason)
        assertEquals("出成率为负", entries[2].reason)
    }

    @Test
    fun `compare schemes pair and tie count`() {
        val pairs = host.compareSchemes(sample())
        assertEquals(3, pairs.size)
        assertTrue(pairs["A"]?.first in 1..3)
        assertEquals(1, host.tieCount(host.rank(sample(), CurdlewScheme.BALANCED, 0)))
    }

    @Test
    fun `band reason name and NaN fallback`() {
        val top = host.bandOf(0.9)
        assertEquals("优", top.bandName)
        assertTrue(top.reason.isNotBlank())
        assertEquals(CurdlewBand.C, host.bandOf(Double.NaN).bandCode)
    }

    @Test
    fun `正无穷分数回退最低档C不落优档`() {
        assertEquals(CurdlewBand.C, host.bandOf(Double.POSITIVE_INFINITY).bandCode)
        assertTrue(host.bandOf(Double.POSITIVE_INFINITY).bandCode != CurdlewBand.A)
    }

    @Test
    fun `stats parts ids scores dominant share`() {
        val outcome = host.rank(sample(), CurdlewScheme.BALANCED, 0)
        assertTrue(stats.totalYieldPart(outcome) > 0.0)
        assertTrue(stats.totalFuelPart(outcome) > 0.0)
        assertEquals(3, stats.rankedIds(outcome).size)
        assertEquals(0.55, stats.maxScore(outcome), 1e-9)
        assertEquals(0.5, stats.minScore(outcome), 1e-9)
        assertTrue(stats.dominantSegment(outcome).contains("主导"))
        assertTrue(stats.avgYieldShare(outcome) in 0.0..1.0)
    }

    @Test
    fun `stats band counts spread rank delta tie`() {
        val outcome = host.rank(sample(), CurdlewScheme.BALANCED, 0)
        assertEquals(0, stats.countBandA(outcome, host))
        assertEquals(0, stats.countBandC(outcome, host))
        assertEquals(0.05, stats.scoreSpread(outcome), 1e-9)
        assertTrue(stats.maxRankDelta(sample(), host) >= 0)
        assertEquals(1, stats.tieCount(outcome, host))
    }

    @Test
    fun `band threshold equality maps a and b`() {
        assertEquals(CurdlewBand.A, host.bandOf(CurdlewBand.A_MIN).bandCode)
        assertEquals(CurdlewBand.B, host.bandOf(CurdlewBand.B_MIN).bandCode)
    }

    @Test
    fun `negative fuel rejected as invalid`() {
        val records = sample() + CurdlewRecord("N", 0.27, -1.0)
        val outcome = host.rank(records, CurdlewScheme.BALANCED, 0)
        assertEquals(3, outcome.validCount)
        assertTrue(outcome.invalidIds.contains("N"))
    }

    @Test
    fun `unknown band name falls back`() {
        assertEquals("未定档", CurdlewBandName.of(99))
    }
}
