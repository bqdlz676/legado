package io.legado.app.core.host.capacweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序单测。
 * 覆盖：正常排序、TopK 截取、贡献分解、两套方案切换、空批/全非法/NaN、
 * k 边界（0/超量）、幂等、汇总空态与自洽校验。
 */
class CapacWeightHostTest {

    private val host = CapacWeightHost()
    private val aggregator = CapacWeightStatsAggregator()

    private fun sampleItems() = listOf(
        VatWeightItem("A", 1000.0, 50.0),
        VatWeightItem("B", 800.0, 40.0),
        VatWeightItem("C", 600.0, 60.0),
        VatWeightItem("D", 1200.0, 80.0)
    )

    @Test
    fun `合法条目排序返回成功码`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertEquals(CapacWeightResult.CODE_OK, r.errorCode)
        assertTrue(r.isValid)
    }

    @Test
    fun `TopK 条数等于给定 K`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 2)
        assertEquals(2, r.topK.size)
    }

    @Test
    fun `全量结果按综合分降序`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 4)
        val composites = r.ranked.map { it.composite }
        assertEquals(composites.sortedDescending(), composites)
    }

    @Test
    fun `榜首为综合分最高者`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        assertEquals(r.ranked.first().id, r.topK.first().id)
    }

    @Test
    fun `每条贡献两段占比之和为一`() {
        val r = host.rank(sampleItems(), WeightScheme.MUD_SAVING, 4)
        assertTrue(aggregator.sharesSelfConsistent(r))
    }

    @Test
    fun `均衡方案权重各半`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 4)
        assertEquals(0.5, r.scheme.weightRatio, 1e-9)
        assertEquals(0.5, r.scheme.weightMud, 1e-9)
    }

    @Test
    fun `省泥优先方案抬高耗泥权重`() {
        val r = host.rank(sampleItems(), WeightScheme.MUD_SAVING, 4)
        assertEquals(0.3, r.scheme.weightRatio, 1e-9)
        assertEquals(0.7, r.scheme.weightMud, 1e-9)
    }

    @Test
    fun `空列表返回空结果且错误码为空输入`() {
        val r = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(CapacWeightResult.CODE_EMPTY_INPUT, r.errorCode)
        assertTrue(r.ranked.isEmpty())
    }

    @Test
    fun `耗泥全为零判全非法`() {
        val bad = listOf(VatWeightItem("X", 100.0, 0.0))
        val r = host.rank(bad, WeightScheme.BALANCED, 3)
        assertEquals(CapacWeightResult.CODE_ALL_INVALID, r.errorCode)
    }

    @Test
    fun `含 NaN 条目被筛除合法条目照常排序`() {
        val mixed = sampleItems() + VatWeightItem("Z", Double.NaN, 20.0)
        val r = host.rank(mixed, WeightScheme.BALANCED, 4)
        assertEquals(4, r.ranked.size)
        assertTrue(r.ranked.none { it.id == "Z" })
    }

    @Test
    fun `K 超过条目数时取全部`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 99)
        assertEquals(sampleItems().size, r.topK.size)
    }

    @Test
    fun `K 为零返回空 TopK`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 0)
        assertTrue(r.topK.isEmpty())
        assertEquals(sampleItems().size, r.ranked.size)
    }

    @Test
    fun `同批同方案重复排序结果一致（幂等）`() {
        val first = host.rank(sampleItems(), WeightScheme.MUD_SAVING, 3)
        val second = host.rank(sampleItems(), WeightScheme.MUD_SAVING, 3)
        assertEquals(first.ranked, second.ranked)
    }

    @Test
    fun `汇总均值为正且榜首与统计最优一致`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 3)
        val stats = aggregator.summarize(r)
        assertTrue(stats.avgComposite > 0.0)
        assertEquals(r.ranked.first().id, stats.bestId)
    }

    @Test
    fun `空结果汇总返回空态对象`() {
        val empty = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        assertEquals(CapacWeightStats.EMPTY, aggregator.summarize(empty))
    }

    @Test
    fun `最末件为综合分最低者`() {
        val r = host.rank(sampleItems(), WeightScheme.BALANCED, 4)
        val stats = aggregator.summarize(r)
        assertEquals(r.ranked.last().id, stats.worstId)
    }
}
