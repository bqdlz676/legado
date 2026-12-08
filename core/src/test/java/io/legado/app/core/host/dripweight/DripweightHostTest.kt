package io.legado.app.core.host.dripweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试。
 * 覆盖：正常排序、两套方案切换、TopK 截取、贡献分解、非法入参、幂等、同分兜底、空态汇总。
 */
class DripweightHostTest {

    private val host = DripweightHost()
    private val stats = DripweightStats()

    @Test
    fun `均衡方案高承泪低耗锡者居首`() {
        val items = listOf(
            DripItem("a", 2.0, 2.0),
            DripItem("b", 8.0, 1.0)
        )
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("b", r.ranked.first().id)
    }

    @Test
    fun `省锡优先方案低耗锡者靠前`() {
        // a 承泪高但耗锡也高，b 承泪低但耗锡很低；省锡口径下 b 反超。
        val items = listOf(
            DripItem("a", 9.0, 6.0),
            DripItem("b", 1.0, 0.2)
        )
        val r = host.rank(items, WeightScheme.TIN_SAVING, 2)
        assertEquals("b", r.ranked.first().id)
    }

    @Test
    fun `TopK 截取指定条数`() {
        val items = (1..5).map { DripItem("id$it", it.toDouble(), it.toDouble()) }
        val r = host.rank(items, WeightScheme.BALANCED, 3)
        assertEquals(3, r.topK.size)
    }

    @Test
    fun `K 大于条数时前列返回全量`() {
        val items = listOf(DripItem("a", 1.0, 1.0), DripItem("b", 2.0, 1.0))
        val r = host.rank(items, WeightScheme.BALANCED, 10)
        assertEquals(2, r.topK.size)
    }

    @Test
    fun `K 为零时前列为空`() {
        val items = listOf(DripItem("a", 1.0, 1.0))
        val r = host.rank(items, WeightScheme.BALANCED, 0)
        assertTrue(r.topK.isEmpty())
    }

    @Test
    fun `单条两段占比之和为一`() {
        val items = listOf(DripItem("a", 3.0, 2.0))
        val r = host.rank(items, WeightScheme.BALANCED, 1)
        val item = r.ranked.first()
        assertEquals(1.0, item.dripShare + item.tinShare, 1.0e-6)
    }

    @Test
    fun `承泪越多承泪段占比越高`() {
        val low = host.rank(listOf(DripItem("a", 0.5, 2.0)), WeightScheme.BALANCED, 1).ranked.first()
        val high = host.rank(listOf(DripItem("b", 9.0, 2.0)), WeightScheme.BALANCED, 1).ranked.first()
        assertTrue(high.dripShare > low.dripShare)
    }

    @Test
    fun `负承泪判无效剔出排序`() {
        val items = listOf(DripItem("a", -1.0, 1.0), DripItem("b", 2.0, 1.0))
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(1, r.invalidCount)
        assertEquals(1, r.ranked.size)
        assertEquals("b", r.ranked.first().id)
    }

    @Test
    fun `NaN 耗锡判无效剔出排序`() {
        val items = listOf(DripItem("a", 2.0, Double.NaN), DripItem("b", 2.0, 1.0))
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(1, r.invalidCount)
        assertEquals("b", r.ranked.first().id)
    }

    // 边界值成对：耗锡恰 0 为合法下沿（判定式 `tin >= 0`，Host:204），紧邻界外第一值 -0.001 判无效；
    // 特殊值：正无穷耗锡同样被有限性拦截，不被饱和函数夹紧。
    @Test
    fun `耗锡零为合法负耗锡与无穷耗锡判无效`() {
        val items = listOf(
            DripItem("ok", 2.0, 0.0),
            DripItem("neg", 2.0, -0.001),
            DripItem("inf", 2.0, Double.POSITIVE_INFINITY)
        )
        val r = host.rank(items, WeightScheme.BALANCED, 3)
        assertEquals(2, r.invalidCount)
        assertEquals("ok", r.ranked.first().id)
    }

    @Test
    fun `全零指标视为有效且得分零`() {
        val r = host.rank(listOf(DripItem("a", 0.0, 0.0)), WeightScheme.BALANCED, 1)
        val item = r.ranked.first()
        assertTrue(item.valid)
        assertEquals(0.0, item.score, 1.0e-6)
    }

    @Test
    fun `同指标两次排序结果一致幂等`() {
        val items = listOf(DripItem("a", 2.0, 1.0), DripItem("b", 3.0, 2.0))
        val first = host.rank(items, WeightScheme.TIN_SAVING, 2)
        val second = host.rank(items, WeightScheme.TIN_SAVING, 2)
        assertEquals(first.ranked.map { it.id }, second.ranked.map { it.id })
    }

    @Test
    fun `同分按标识升序兜底`() {
        val items = listOf(DripItem("b", 1.0, 1.0), DripItem("a", 1.0, 1.0))
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("a", r.ranked.first().id)
    }

    @Test
    fun `空结果汇总返回全零确定对象`() {
        val empty = host.rank(emptyList(), WeightScheme.BALANCED, 3)
        val s = stats.summarize(empty)
        assertEquals(0, s.total)
        assertEquals(0, s.rankedCount)
        assertEquals(0.0, s.avgScore, 1.0e-6)
        assertEquals("", s.topId)
    }

    @Test
    fun `汇总平均分只计有效台次`() {
        val items = listOf(
            DripItem("a", 2.0, 1.0),
            DripItem("b", -1.0, 1.0)
        )
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        val s = stats.summarize(r)
        assertEquals(1, s.rankedCount)
        assertEquals(1, s.invalidCount)
    }

    @Test
    fun `两套方案权重互不相同`() {
        assertTrue(WeightScheme.BALANCED.dripWeight != WeightScheme.TIN_SAVING.dripWeight)
        assertTrue(WeightScheme.BALANCED.tinWeight != WeightScheme.TIN_SAVING.tinWeight)
    }

    @Test
    fun `汇总首位标识取排名第一台次`() {
        val items = listOf(DripItem("a", 2.0, 2.0), DripItem("b", 8.0, 1.0))
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        val s = stats.summarize(r)
        assertEquals("b", s.topId)
    }

    @Test
    fun `排序结果按得分降序`() {
        val items = listOf(
            DripItem("a", 1.0, 3.0),
            DripItem("b", 5.0, 1.0),
            DripItem("c", 3.0, 2.0)
        )
        val r = host.rank(items, WeightScheme.BALANCED, 3)
        for (i in 1 until r.ranked.size) {
            assertTrue(r.ranked[i - 1].score >= r.ranked[i].score)
        }
    }

    @Test
    fun `无效件不计入有效占比均值`() {
        val items = listOf(
            DripItem("a", 4.0, 1.0),
            DripItem("b", Double.POSITIVE_INFINITY, 1.0)
        )
        val r = host.rank(items, WeightScheme.TIN_SAVING, 2)
        val s = stats.summarize(r)
        assertEquals(1, s.rankedCount)
        assertTrue(s.avgDripShare in 0.0..1.0)
        assertTrue(s.avgTinShare in 0.0..1.0)
    }

    @Test
    fun `名次回查前列标识与方案套数`() {
        val items = listOf(DripItem("a", 2.0, 2.0), DripItem("b", 8.0, 1.0))
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(1, host.rankOf("b", r))
        assertEquals(0, host.rankOf("missing", r))
        assertEquals(listOf("b", "a"), host.topIds(r))
        assertEquals(2, host.schemeCount())
    }

    @Test
    fun `方案权重与理论得分区间`() {
        val (drip, tin) = host.schemeWeights(WeightScheme.BALANCED)
        assertEquals(0.5, drip, 1e-9)
        assertEquals(0.5, tin, 1e-9)
        val (lo, hi) = host.theoreticalRange(WeightScheme.BALANCED)
        assertEquals(0.0, lo, 1e-9)
        assertEquals(1.0, hi, 1e-9)
    }

    @Test
    fun `有效清单过滤负值且标识按名次序`() {
        val items = listOf(DripItem("a", -1.0, 1.0), DripItem("b", 2.0, 1.0))
        assertEquals(listOf("b"), host.validItems(items).map { it.id })
        val r = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(listOf("b"), host.idsOf(r))
    }
}
