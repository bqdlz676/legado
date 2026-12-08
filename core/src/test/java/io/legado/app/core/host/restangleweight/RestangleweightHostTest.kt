package io.legado.app.core.host.restangleweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重排序模块测试：覆盖两套方案、TopK、贡献分解、归一化截断、非法条目与批量统计。 */
class RestangleweightHostTest {

    private val host = RestangleweightHost()

    @Test
    fun `均衡方案下均匀度高者排前`() {
        val items = listOf(
            PillowScoreItem("a", 90.0, 1.0),
            PillowScoreItem("b", 60.0, 1.0)
        )
        val ranked = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("a", ranked.first().id)
    }

    @Test
    fun `开片优先方案权重为七成三成`() {
        assertEquals(0.7, WeightScheme.EVENNESS_FIRST.evennessWeight, 1e-9)
        assertEquals(0.3, WeightScheme.EVENNESS_FIRST.glazeWeight, 1e-9)
    }

    @Test
    fun `TopK 只返回前几名`() {
        val items = listOf(
            PillowScoreItem("a", 90.0, 1.0),
            PillowScoreItem("b", 70.0, 1.0),
            PillowScoreItem("c", 50.0, 1.0)
        )
        val ranked = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals(2, ranked.size)
    }

    @Test
    fun `两段贡献占比之和为一`() {
        val items = listOf(PillowScoreItem("a", 80.0, 1.2))
        val r = host.rank(items, WeightScheme.BALANCED, 1).first()
        assertEquals(1.0, r.evennessShare + r.glazeShare, 1e-9)
    }

    @Test
    fun `开片段贡献等于权重乘归一化均匀度`() {
        val items = listOf(PillowScoreItem("a", 100.0, 0.0))
        val r = host.rank(items, WeightScheme.BALANCED, 1).first()
        assertEquals(0.5, r.evennessContrib, 1e-9)
        assertEquals(0.0, r.glazeContrib, 1e-9)
    }

    @Test
    fun `釉厚段贡献等于权重乘归一化釉厚`() {
        val items = listOf(PillowScoreItem("a", 0.0, 2.0))
        val r = host.rank(items, WeightScheme.BALANCED, 1).first()
        assertEquals(0.0, r.evennessContrib, 1e-9)
        assertEquals(0.5, r.glazeContrib, 1e-9)
    }

    @Test
    fun `NaN 条目判无效并排末尾`() {
        val items = listOf(
            PillowScoreItem("a", 80.0, 1.0),
            PillowScoreItem("bad", Double.NaN, 1.0)
        )
        val ranked = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("a", ranked.first().id)
        assertTrue(!ranked.last().valid)
    }

    @Test
    fun `同一批两次排序结果一致幂等`() {
        val items = listOf(
            PillowScoreItem("a", 70.0, 1.0),
            PillowScoreItem("b", 90.0, 0.5)
        )
        val first = host.rank(items, WeightScheme.BALANCED, 2).map { it.id }
        val second = host.rank(items, WeightScheme.BALANCED, 2).map { it.id }
        assertEquals(first, second)
    }

    @Test
    fun `同分按标识字典序兜底`() {
        val items = listOf(
            PillowScoreItem("b", 50.0, 1.0),
            PillowScoreItem("a", 50.0, 1.0)
        )
        val ranked = host.rank(items, WeightScheme.BALANCED, 2)
        assertEquals("a", ranked.first().id)
    }

    @Test
    fun `均匀度超百分制截断为一`() {
        val items = listOf(PillowScoreItem("a", 200.0, 0.0))
        val r = host.rank(items, WeightScheme.BALANCED, 1).first()
        assertEquals(0.5, r.totalScore, 1e-9)
    }

    @Test
    fun `釉厚超上限截断为一`() {
        val items = listOf(PillowScoreItem("a", 0.0, 5.0))
        val r = host.rank(items, WeightScheme.BALANCED, 1).first()
        assertEquals(0.5, r.totalScore, 1e-9)
    }

    @Test
    fun `总分零时两段占比各记五成`() {
        val items = listOf(PillowScoreItem("a", 0.0, 0.0))
        val r = host.rank(items, WeightScheme.BALANCED, 1).first()
        assertEquals(0.5, r.evennessShare, 1e-9)
        assertEquals(0.5, r.glazeShare, 1e-9)
    }

    @Test
    fun `批量统计记头名与有效数`() {
        val items = listOf(
            PillowScoreItem("a", 90.0, 1.0),
            PillowScoreItem("b", 60.0, 1.0)
        )
        val results = host.rank(items, WeightScheme.BALANCED, 2)
        val stats = WeightStats.compute(results, WeightScheme.BALANCED)
        assertEquals("a", stats.topId)
        assertEquals(2, stats.validCount)
    }

    @Test
    fun `空批次统计头名为空串`() {
        val stats = WeightStats.empty(WeightScheme.BALANCED)
        assertEquals("", stats.topId)
        assertEquals(0.0, stats.avgScore, 1e-9)
    }

    @Test
    fun `两套方案权重注记不同`() {
        val balanced = WeightStats.empty(WeightScheme.BALANCED)
        val first = WeightStats.empty(WeightScheme.EVENNESS_FIRST)
        assertEquals("均衡", balanced.schemeLabel)
        assertEquals("开片优先", first.schemeLabel)
    }

    @Test
    fun `并列分组把同分枕品归到一组`() {
        val items = listOf(
            PillowScoreItem("a", 50.0, 1.0),
            PillowScoreItem("b", 50.0, 1.0)
        )
        val groups = host.tieGroups(items, WeightScheme.BALANCED)
        assertEquals(1, groups.size)
        assertEquals(2, groups.values.first().size)
    }

    @Test
    fun `无效条目计入无效数`() {
        val items = listOf(
            PillowScoreItem("a", 80.0, 1.0),
            PillowScoreItem("bad", Double.NaN, Double.NaN)
        )
        val results = host.rank(items, WeightScheme.BALANCED, 2)
        val stats = WeightStats.compute(results, WeightScheme.BALANCED)
        assertEquals(1, stats.invalidCount)
    }

    @Test
    fun `upper bound endpoints keep normalized full score`() {
        val items = listOf(PillowScoreItem("a", 100.0, 2.0))
        val r = host.rank(items, WeightScheme.BALANCED, 1).first()
        assertEquals(1.0, r.evennessNorm, 1e-9)
        assertEquals(1.0, r.glazeNorm, 1e-9)
        assertEquals(1.0, r.totalScore, 1e-9)
        assertEquals(100.0, r.scorePercent, 1e-9)
    }

    @Test
    fun `score equal to good threshold stays in good band`() {
        val items = listOf(PillowScoreItem("a", 100.0, 0.4))
        val r = host.rank(items, WeightScheme.BALANCED, 1).first()
        assertEquals(60.0, r.scorePercent, 1e-9)
        assertEquals("良", r.band)
    }
}
