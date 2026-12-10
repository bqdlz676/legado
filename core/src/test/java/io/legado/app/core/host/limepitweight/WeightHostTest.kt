package io.legado.app.core.host.limepitweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// 双权重排序模块测试：覆盖两套方案排序、TopK 截取、贡献占比分解、
// 非法批次拒收、平场归一化、幂等、空态与方案对照。

class WeightHostTest {

    private val host = WeightHost()
    private val stats = WeightStats()

    private fun sampleItems() = listOf(
        WeightItem("A", 0.8, 10.0),
        WeightItem("B", 0.4, 20.0),
        WeightItem("C", 0.6, 15.0)
    )

    @Test
    fun `均衡方案成革率高且省工者居首`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 10)
        assertEquals("A", result.accepted.first().id)
        assertEquals(3, result.accepted.size)
    }

    @Test
    fun `排名序号从 1 连续编定`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 10)
        assertEquals(1, result.accepted[0].rank)
        assertEquals(2, result.accepted[1].rank)
        assertEquals(3, result.accepted[2].rank)
    }

    @Test
    fun `TopK 截取不超过上限`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertEquals(2, result.accepted.size)
    }

    @Test
    fun `逐条占比两段之和趋近 1`() {
        val result = host.rank(sampleItems(), WeightScheme.YIELD_FIRST, 10)
        result.accepted.forEach { rank ->
            assertEquals(1.0, rank.yieldShare + rank.laborShare, 1e-9)
        }
    }

    @Test
    fun `成革优先方案成革段贡献权重更高`() {
        val result = host.rank(sampleItems(), WeightScheme.YIELD_FIRST, 10)
        val top = result.accepted.first()
        assertTrue(top.yieldContrib >= top.laborContrib)
    }

    @Test
    fun `成革率 NaN 批次拒收`() {
        val items = listOf(WeightItem("X", Double.NaN, 10.0))
        val result = host.rank(items, WeightScheme.BALANCED, 10)
        assertEquals(0, result.accepted.size)
        assertEquals(WeightCode.YIELD_NAN, result.rejected.first().code)
    }

    @Test
    fun `工时 NaN 批次拒收`() {
        val items = listOf(WeightItem("X", 0.5, Double.NaN))
        val result = host.rank(items, WeightScheme.BALANCED, 10)
        assertEquals(WeightCode.HOURS_NAN, result.rejected.first().code)
    }

    @Test
    fun `负成革率批次拒收`() {
        val items = listOf(WeightItem("X", -0.2, 10.0))
        val result = host.rank(items, WeightScheme.BALANCED, 10)
        assertEquals(WeightCode.YIELD_NEGATIVE, result.rejected.first().code)
    }

    @Test
    fun `负工时批次拒收`() {
        val items = listOf(WeightItem("X", 0.5, -3.0))
        val result = host.rank(items, WeightScheme.BALANCED, 10)
        assertEquals(WeightCode.HOURS_NEGATIVE, result.rejected.first().code)
    }

    @Test
    fun `全批同值归一化取中位不出现 NaN`() {
        val items = listOf(WeightItem("A", 0.5, 10.0), WeightItem("B", 0.5, 10.0))
        val result = host.rank(items, WeightScheme.BALANCED, 10)
        result.accepted.forEach { rank ->
            assertTrue(rank.score.isFinite())
            assertTrue(rank.yieldShare.isFinite())
        }
    }

    @Test
    fun `同一入参重复排名顺序一致幂等`() {
        val first = host.rank(sampleItems(), WeightScheme.BALANCED, 10)
        val second = host.rank(sampleItems(), WeightScheme.BALANCED, 10)
        assertEquals(first.accepted.map { it.id }, second.accepted.map { it.id })
    }

    @Test
    fun `空批返回空排名表不返回 null`() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED, 10)
        assertTrue(result.accepted.isEmpty())
        assertTrue(result.rejected.isEmpty())
    }

    @Test
    fun `两套方案对照各自给出编号表`() {
        val comparison = host.compareSchemes(sampleItems())
        assertEquals(2, comparison.size)
        assertTrue(comparison.containsKey(WeightScheme.BALANCED))
        assertTrue(comparison.containsKey(WeightScheme.YIELD_FIRST))
    }

    @Test
    fun `方案切换可统计名次变动条数`() {
        val items = listOf(
            WeightItem("A", 0.9, 20.0),
            WeightItem("B", 0.3, 5.0),
            WeightItem("C", 0.6, 12.5)
        )
        val flips = host.rankFlipCount(items, WeightScheme.BALANCED, WeightScheme.YIELD_FIRST)
        assertTrue(flips >= 0)
        assertTrue(flips <= 3)
    }

    @Test
    fun `拒收批次按原因码归组计数`() {
        val items = listOf(
            WeightItem("X", Double.NaN, 10.0),
            WeightItem("Y", 0.5, -1.0)
        )
        val result = host.rank(items, WeightScheme.BALANCED, 10)
        val tally = host.rejectedTally(result)
        assertEquals(1, tally[WeightCode.YIELD_NAN])
        assertEquals(1, tally[WeightCode.HOURS_NEGATIVE])
    }

    @Test
    fun `非法批次单条分解返回 null`() {
        val rank = host.decompose(WeightItem("X", Double.NaN, 10.0), WeightScheme.BALANCED, sampleItems())
        assertEquals(null, rank)
    }

    @Test
    fun `汇总记录榜首与均分`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 10)
        val summary = stats.summarize(result)
        assertEquals("A", summary.topId)
        assertTrue(summary.avgScore > 0.0)
        assertEquals(3, summary.acceptedCount)
    }

    @Test
    fun `输入总条数按原始批次计入`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 10)
        assertEquals(3, result.totalInput)
    }

    @Test
    fun `空汇总榜首为空串且计数归零`() {
        val summary = stats.empty(WeightScheme.BALANCED)
        assertEquals("", summary.topId)
        assertEquals(0, summary.acceptedCount)
        assertEquals(0.0, summary.avgScore, 1e-9)
    }

    @Test
    fun `贡献结构差为成革段均值减工时段均值`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 10)
        val summary = stats.summarize(result)
        assertEquals(summary.avgYieldShare - summary.avgLaborShare, stats.contributionGap(result), 1e-9)
    }

    @Test
    fun `分数合计等于各条目分数之和`() {
        val result = host.rank(sampleItems(), WeightScheme.BALANCED, 10)
        val expected = result.accepted.sumOf { it.score }
        assertEquals(expected, stats.totalScore(result), 1e-9)
    }

    @Test
    fun `分数分档按高中低阈值判定`() {
        assertEquals("高", stats.scoreBand(0.7))
        assertEquals("中", stats.scoreBand(0.5))
        assertEquals("低", stats.scoreBand(0.1))
    }

    @Test
    fun `空编号条目补默认号`() {
        val result = host.rank(listOf(WeightItem("", 0.6, 15.0)), WeightScheme.BALANCED, 10)
        assertEquals("未编号", result.accepted.first().id)
    }

    @Test
    fun `score band boundary thresholds`() {
        assertEquals("高", stats.scoreBand(0.66))
        assertEquals("中", stats.scoreBand(0.33))
        assertEquals("低", stats.scoreBand(Double.NaN))
    }

    @Test
    fun `decompose legal entry returns detail`() {
        val rank = host.decompose(WeightItem("A", 0.8, 10.0), WeightScheme.BALANCED, sampleItems())
        assertNotNull(rank)
    }

    @Test
    fun `scheme weight sum equals one`() {
        assertEquals(1.0, WeightScheme.BALANCED.weightSum, 1e-12)
        assertEquals(1.0, WeightScheme.YIELD_FIRST.weightSum, 1e-12)
    }
}
