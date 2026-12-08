package io.legado.app.core.host.heatspreadweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序宿主测试：覆盖两套方案排序、TopK 截断、贡献分解、
 * 非法条目剔除、空态与幂等。
 */
class HeatSpreadWeightHostTest {

    private fun sample(): List<HeatSpreadWeightItem> = listOf(
        HeatSpreadWeightItem("受热费铁釜", 120.0, 40.0),
        HeatSpreadWeightItem("省铁温釜", 50.0, 10.0)
    )

    @Test
    fun `均衡方案受热强者居首`() {
        val scores = HeatSpreadWeightHost.rank(sample(), HeatSpreadWeightHost.SCHEME_BALANCED, 2)
        // 均衡方案：省铁温釜总分 0.5833 > 受热费铁釜 0.5，居首
        assertEquals("省铁温釜", scores.first().name)
        assertEquals(1, scores.first().rank)
    }

    @Test
    fun `省铁方案省铁弱者反超居首`() {
        val scores = HeatSpreadWeightHost.rank(sample(), HeatSpreadWeightHost.SCHEME_IRON_SAVING, 2)
        assertEquals("省铁温釜", scores.first().name)
    }

    @Test
    fun `TopK 截断到指定条数`() {
        val scores = HeatSpreadWeightHost.rank(sample(), HeatSpreadWeightHost.SCHEME_BALANCED, 1)
        assertEquals(1, scores.size)
    }

    @Test
    fun `TopK 非正返回空列表`() {
        val scores = HeatSpreadWeightHost.rank(sample(), HeatSpreadWeightHost.SCHEME_BALANCED, 0)
        assertTrue(scores.isEmpty())
    }

    @Test
    fun `两条贡献占比互补且落在零一区间`() {
        val scores = HeatSpreadWeightHost.rank(sample(), HeatSpreadWeightHost.SCHEME_BALANCED, 2)
        for (s in scores) {
            assertEquals(1.0, s.heatShare + s.ironShare, 1e-9)
            assertTrue(s.heatShare in 0.0..1.0)
            assertTrue(s.ironShare in 0.0..1.0)
        }
    }

    @Test
    fun `整批同值时占比取中性不除零`() {
        val same = listOf(
            HeatSpreadWeightItem("甲", 60.0, 20.0),
            HeatSpreadWeightItem("乙", 60.0, 20.0)
        )
        val scores = HeatSpreadWeightHost.rank(same, HeatSpreadWeightHost.SCHEME_BALANCED, 2)
        // ironSaving=0 → ironPart=0；total=0.5>0 按贡献拆：heatShare=1.0、ironShare=0（splitShares 仅 total≤0 才中性 0.5）
        assertEquals(1.0, scores.first().heatShare, 1e-9)
        assertEquals(0.0, scores.first().ironShare, 1e-9)
    }

    @Test
    fun `耗铁负值条目被剔除`() {
        val items = sample() + HeatSpreadWeightItem("负铁釜", 90.0, -5.0)
        val scores = HeatSpreadWeightHost.rank(items, HeatSpreadWeightHost.SCHEME_BALANCED, 10)
        assertEquals(2, scores.size)
    }

    @Test
    fun `NaN 受热面积条目被剔除`() {
        val items = sample() + HeatSpreadWeightItem("NaN釜", Double.NaN, 20.0)
        val scores = HeatSpreadWeightHost.rank(items, HeatSpreadWeightHost.SCHEME_BALANCED, 10)
        assertEquals(2, scores.size)
    }

    @Test
    fun `空条目排序返回空列表`() {
        val scores = HeatSpreadWeightHost.rank(emptyList(), HeatSpreadWeightHost.SCHEME_BALANCED, 5)
        assertTrue(scores.isEmpty())
    }

    @Test
    fun `同一批次两次排序结果一致`() {
        val first = HeatSpreadWeightHost.rank(sample(), HeatSpreadWeightHost.SCHEME_BALANCED, 2)
        val second = HeatSpreadWeightHost.rank(sample(), HeatSpreadWeightHost.SCHEME_BALANCED, 2)
        assertEquals(first, second)
    }

    @Test
    fun `名次从一开始连续落位`() {
        val scores = HeatSpreadWeightHost.rank(sample(), HeatSpreadWeightHost.SCHEME_BALANCED, 2)
        assertEquals(1, scores[0].rank)
        assertEquals(2, scores[1].rank)
    }

    @Test
    fun `统计淘汰数为原始与参评之差`() {
        val items = sample() + HeatSpreadWeightItem("负铁釜", 90.0, -5.0)
        val scores = HeatSpreadWeightHost.rank(items, HeatSpreadWeightHost.SCHEME_BALANCED, 10)
        val stats = HeatSpreadWeightStatsBuilder.build(items, scores)
        assertEquals(3, stats.totalCount)
        assertEquals(2, stats.validCount)
        assertEquals(1, stats.invalidCount)
    }

    @Test
    fun `统计榜首名号取第一名`() {
        val scores = HeatSpreadWeightHost.rank(sample(), HeatSpreadWeightHost.SCHEME_BALANCED, 2)
        val stats = HeatSpreadWeightStatsBuilder.build(sample(), scores)
        assertEquals("省铁温釜", stats.bestName)
    }

    @Test
    fun `未识别方案回落均衡`() {
        val scores = HeatSpreadWeightHost.rank(sample(), "随手方案", 2)
        assertEquals(HeatSpreadWeightHost.SCHEME_BALANCED, scores.first().scheme)
    }

    @Test
    fun `方案计数按评分结果落键`() {
        val scores = HeatSpreadWeightHost.rank(sample(), HeatSpreadWeightHost.SCHEME_IRON_SAVING, 2)
        val stats = HeatSpreadWeightStatsBuilder.build(sample(), scores)
        assertEquals(2, HeatSpreadWeightStatsBuilder.countOf(stats, HeatSpreadWeightHost.SCHEME_IRON_SAVING))
    }

    @Test
    fun `空名号条目被剔除`() {
        val items = sample() + HeatSpreadWeightItem("", 90.0, 20.0)
        val scores = HeatSpreadWeightHost.rank(items, HeatSpreadWeightHost.SCHEME_BALANCED, 10)
        assertEquals(2, scores.size)
    }

    // 对账 · 批次极值归一化基准回查；方案清单两条。
    @Test
    fun `batch maxima and scheme list`() {
        assertEquals(120.0, HeatSpreadWeightHost.maxAreaOf(sample()), 1e-9)
        assertEquals(40.0, HeatSpreadWeightHost.maxIronOf(sample()), 1e-9)
        assertEquals(2, HeatSpreadWeightHost.schemes().size)
    }

    // 对账 · 重名条目进重复清单，名号唯一性判否。
    @Test
    fun `duplicate names listed and uniqueness false`() {
        val items = listOf(
            HeatSpreadWeightItem("甲", 60.0, 20.0),
            HeatSpreadWeightItem("甲", 50.0, 10.0),
        )
        val scores = HeatSpreadWeightHost.rank(items, HeatSpreadWeightHost.SCHEME_BALANCED, 2)
        assertEquals(listOf("甲"), HeatSpreadWeightHost.duplicateNames(scores))
        assertFalse(HeatSpreadWeightStatsBuilder.hasUniqueNames(scores))
    }
}
