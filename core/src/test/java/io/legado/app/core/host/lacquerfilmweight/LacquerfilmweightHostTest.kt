package io.legado.app.core.host.lacquerfilmweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：正常排序 / TopK / 方案切换 / 贡献分解 / 边界与非法 / 幂等 / 空态。
 */
class LacquerfilmweightHostTest {

    private val host = LacquerfilmweightHost()

    private val items = listOf(
        WeightItem("甲", 0.50, 2.0),
        WeightItem("乙", 0.30, 1.0),
        WeightItem("丙", 0.40, 1.5),
    )

    @Test
    fun `均衡方案下短工时条目排名靠前`() {
        val result = host.rank(items, 3, WeightScheme.BALANCED)
        assertTrue(result.ok)
        assertEquals(3, result.scores.size)
        assertEquals("乙", result.topK.first().id)
    }

    @Test
    fun `TopK 按要求截断条数`() {
        val result = host.rank(items, 2, WeightScheme.BALANCED)
        assertEquals(2, result.topK.size)
        assertEquals(result.scores.first().id, result.topK.first().id)
    }

    @Test
    fun `两套方案权重和均为 1`() {
        assertEquals(1.0, WeightScheme.BALANCED.areaWeight + WeightScheme.BALANCED.hourWeight, 1e-12)
        assertEquals(1.0, WeightScheme.AREA_FIRST.areaWeight + WeightScheme.AREA_FIRST.hourWeight, 1e-12)
    }

    @Test
    fun `面积优先方案标签正确带出`() {
        val result = host.rank(items, 3, WeightScheme.AREA_FIRST)
        assertEquals("面积优先", result.schemeLabel)
        assertTrue(result.ok)
    }

    @Test
    fun `每条贡献占比之和为 1`() {
        val result = host.rank(items, 3, WeightScheme.BALANCED)
        for (score in result.scores) {
            assertEquals(1.0, score.areaRatio + score.hourRatio, 1e-9)
        }
    }

    @Test
    fun `贡献占比均为非负`() {
        val result = host.rank(items, 3, WeightScheme.AREA_FIRST)
        for (score in result.scores) {
            assertTrue(score.areaRatio >= 0.0)
            assertTrue(score.hourRatio >= 0.0)
        }
    }

    @Test
    fun `空列表返回空态且不抛异常`() {
        val result = host.rank(emptyList(), 3, WeightScheme.BALANCED)
        assertEquals(WeightErrorCode.EMPTY_ITEMS, result.code)
        assertTrue(result.scores.isEmpty())
        assertTrue(result.topK.isEmpty())
    }

    @Test
    fun `单条样本可正常排序`() {
        val single = listOf(WeightItem("独", 0.20, 1.0))
        val result = host.rank(single, 1, WeightScheme.BALANCED)
        assertTrue(result.ok)
        assertEquals(1, result.scores.size)
        assertEquals(1, result.scores.first().rank)
    }

    @Test
    fun `面积含 NaN 拒绝`() {
        val bad = listOf(WeightItem("丁", Double.NaN, 1.0))
        val result = host.rank(bad, 1, WeightScheme.BALANCED)
        assertEquals(WeightErrorCode.NAN_INPUT, result.code)
    }

    @Test
    fun `工时含 NaN 拒绝`() {
        val bad = listOf(WeightItem("丁", 0.20, Double.NaN))
        val result = host.rank(bad, 1, WeightScheme.BALANCED)
        assertEquals(WeightErrorCode.NAN_INPUT, result.code)
    }

    @Test
    fun `面积含正无穷拒绝`() {
        val bad = listOf(WeightItem("丁", Double.POSITIVE_INFINITY, 1.0))
        val result = host.rank(bad, 1, WeightScheme.BALANCED)
        assertEquals(WeightErrorCode.NAN_INPUT, result.code)
    }

    @Test
    fun `工时含负无穷拒绝`() {
        val bad = listOf(WeightItem("丁", 0.20, Double.NEGATIVE_INFINITY))
        val result = host.rank(bad, 1, WeightScheme.BALANCED)
        assertEquals(WeightErrorCode.NAN_INPUT, result.code)
    }

    @Test
    fun `负面积拒绝`() {
        val bad = listOf(WeightItem("丁", -0.10, 1.0))
        val result = host.rank(bad, 1, WeightScheme.BALANCED)
        assertEquals(WeightErrorCode.NEGATIVE_INPUT, result.code)
    }

    @Test
    fun `负工时拒绝`() {
        val bad = listOf(WeightItem("丁", 0.20, -0.5))
        val result = host.rank(bad, 1, WeightScheme.BALANCED)
        assertEquals(WeightErrorCode.NEGATIVE_INPUT, result.code)
    }

    @Test
    fun `幂等：同输入两次排序编号顺序一致`() {
        val first = host.rank(items, 3, WeightScheme.BALANCED).scores.map { it.id }
        val second = host.rank(items, 3, WeightScheme.BALANCED).scores.map { it.id }
        assertEquals(first, second)
    }

    @Test
    fun `总分相同时按编号升序稳定兜底`() {
        val tied = listOf(
            WeightItem("b", 0.40, 2.0),
            WeightItem("a", 0.40, 2.0),
        )
        val result = host.rank(tied, 2, WeightScheme.BALANCED)
        assertEquals("a", result.scores.first().id)
        assertEquals("b", result.scores.last().id)
    }

    @Test
    fun `TopK 为 0 返回空切片`() {
        val result = host.rank(items, 0, WeightScheme.BALANCED)
        assertTrue(result.topK.isEmpty())
    }

    @Test
    fun `空态统计为全零`() {
        val stats = WeightStats.Empty
        assertEquals(0, stats.rankedCount)
        assertEquals(0.0, stats.bestComposite, 1e-12)
        assertEquals(0, stats.schemeCalls)
    }

    @Test
    fun `累计统计刷新最优总分与方案计数`() {
        val result = host.rank(items, 3, WeightScheme.AREA_FIRST)
        val sample = host.toSample(result, WeightScheme.AREA_FIRST)
        val stats = host.record(WeightStats.Empty, sample)
        assertEquals(1, stats.rankedCount)
        assertEquals(1, stats.areaFirstCount)
        assertEquals(0, stats.balancedCount)
        assertTrue(stats.bestComposite > 0.0)
    }
}
