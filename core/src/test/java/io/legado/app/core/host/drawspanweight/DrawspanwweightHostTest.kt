package io.legado.app.core.host.drawspanweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 权重包测试：覆盖两套方案得分、占比分解、降序排序、TopK、非法入参、幂等与空态统计。
class DrawspanweightHostTest {

    private val host = DrawspanweightHost()

    private fun sampleItems(): List<WeightItem> {
        return listOf(
            WeightItem("A", 0.9, 0.2, 60.0, 80.0),
            WeightItem("B", 0.6, 0.4, 40.0, 70.0),
            WeightItem("C", 0.8, 0.1, 80.0, 90.0)
        )
    }

    @Test
    fun `均衡档得分按两半加权`() {
        val model = host.entry(sampleItems()[0], SCHEME_BALANCED, 1)
        val expected = 0.5 * 0.9 + 0.5 * (1.0 - 0.2)
        assertEquals(expected, model.score, 1e-9)
    }

    @Test
    fun `射远优先档张力权重更高`() {
        val balanced = host.entry(sampleItems()[0], SCHEME_BALANCED, 1)
        val rangeFirst = host.entry(sampleItems()[0], SCHEME_RANGE_FIRST, 1)
        val (wtRange, _) = host.weightsOf(SCHEME_RANGE_FIRST)
        assertEquals(0.7, wtRange, 1e-9)
        assertTrue(rangeFirst.score > balanced.score)
    }

    @Test
    fun `省弦量为一减弦耗`() {
        val model = host.entry(sampleItems()[0], SCHEME_BALANCED, 1)
        assertEquals(0.8, model.wearSaving(), 1e-9)
    }

    @Test
    fun `两段贡献占比合计接近一`() {
        val model = host.entry(sampleItems()[0], SCHEME_BALANCED, 1)
        assertEquals(1.0, model.contributionSum(), 1e-9)
    }

    @Test
    fun `排序按得分降序`() {
        val ranked = host.rank(sampleItems(), SCHEME_BALANCED, 3)
        val valid = host.validOnly(ranked)
        assertTrue(valid[0].score >= valid[1].score)
        assertTrue(valid[1].score >= valid[2].score)
    }

    @Test
    fun `TopK 只取前两条`() {
        val top = host.topK(sampleItems(), SCHEME_BALANCED, 2)
        assertEquals(2, top.size)
    }

    @Test
    fun `同分按编号升序定先后`() {
        val tied = listOf(
            WeightItem("C", 0.8, 0.1, 80.0, 90.0),
            WeightItem("A", 0.9, 0.2, 60.0, 80.0)
        )
        val ranked = host.rank(tied, SCHEME_BALANCED, 2)
        assertEquals("A", ranked[0].id)
    }

    @Test
    fun `张力越界判非法`() {
        val item = WeightItem("X", 1.5, 0.2, 60.0, 80.0)
        val model = host.entry(item, SCHEME_BALANCED, 1)
        assertEquals(WEIGHT_ERR_RANGE, model.code)
    }

    @Test
    fun `弦耗越界判非法`() {
        val item = WeightItem("X", 0.9, -0.1, 60.0, 80.0)
        val model = host.entry(item, SCHEME_BALANCED, 1)
        assertEquals(WEIGHT_ERR_RANGE, model.code)
    }

    @Test
    fun `张力 NaN 判数值脏`() {
        val item = WeightItem("X", Double.NaN, 0.2, 60.0, 80.0)
        val model = host.entry(item, SCHEME_BALANCED, 1)
        assertEquals(WEIGHT_ERR_NUMERIC, model.code)
    }

    @Test
    fun `非法条目得分落零不进榜单`() {
        val items = sampleItems() + WeightItem("Z", 2.0, 0.2, 60.0, 80.0)
        val ranked = host.rank(items, SCHEME_BALANCED, 3)
        assertTrue(ranked.none { it.id == "Z" && it.isValid() })
    }

    @Test
    fun `重复排序幂等一致`() {
        val first = host.rank(sampleItems(), SCHEME_BALANCED, 3)
        val second = host.rank(sampleItems(), SCHEME_BALANCED, 3)
        assertEquals(first.map { it.id }, second.map { it.id })
    }

    @Test
    fun `空批量统计回落零不除零`() {
        val stats = DrawspanweightStatsCollector().tally(emptyList(), SCHEME_BALANCED)
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.averageScore, 1e-9)
        assertEquals("", stats.topId)
    }

    @Test
    fun `批量统计有效与非法计数`() {
        val items = sampleItems() + WeightItem("Z", 2.0, 0.2, 60.0, 80.0)
        val entries = items.map { host.entry(it, SCHEME_BALANCED, 0) }
        val stats = DrawspanweightStatsCollector().tally(entries, SCHEME_BALANCED)
        assertEquals(4, stats.total)
        assertEquals(3, stats.valid)
        assertEquals(1, stats.invalid)
    }

    @Test
    fun `高张力件数统计`() {
        val entries = sampleItems().map { host.entry(it, SCHEME_BALANCED, 0) }
        assertEquals(2, DrawspanweightStatsCollector().highTensionCount(entries))
    }

    @Test
    fun `未知方案回落均衡档`() {
        val (wt, ww) = host.weightsOf("unknown")
        assertEquals(BALANCED_TENSION, wt, 1e-9)
        assertEquals(BALANCED_WEAR, ww, 1e-9)
    }

    @Test
    fun `综合分直算与方案定名具体值`() {
        assertEquals(0.85, host.scoreOf(0.9, 0.2, SCHEME_BALANCED), 1e-9)
        assertEquals("均衡", host.schemeName("unknown"))
    }

    @Test
    fun `校验码与量程边界`() {
        assertEquals(WEIGHT_ERR_NUMERIC, host.validate(Double.NaN, 0.2))
        assertEquals(WEIGHT_ERR_RANGE, host.validate(0.9, -0.1))
        assertTrue(host.inRange(0.5, 0.5))
        assertTrue(!host.inRange(1.5, 0.2))
    }

    @Test
    fun `废品率与榜首条目具体值`() {
        val items = sampleItems() + WeightItem("Z", 2.0, 0.2, 60.0, 80.0)
        val entries = items.map { host.entry(it, SCHEME_BALANCED, 0) }
        val collector = DrawspanweightStatsCollector()
        assertEquals(0.25, collector.rejectRate(entries), 1e-9)
        assertEquals("A", collector.topEntry(entries)!!.id)
    }
}
