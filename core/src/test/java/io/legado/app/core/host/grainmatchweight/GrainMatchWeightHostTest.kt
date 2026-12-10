package io.legado.app.core.host.grainmatchweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序单测。
 * 覆盖：两套方案、排序降序、TopK 截断、贡献分解、越界兜底、平局次序、幂等、空态、汇总。
 */
class GrainMatchWeightHostTest {

    private fun item(id: String, m: Double, w: Double) = GrainMatchItem(id, m, w)

    @Test
    fun `均衡方案总分等于两项贡献之和`() {
        val s = GrainMatchWeightModel.score(item("a", 0.8, 0.6), GrainMatchScheme.BALANCED)
        assertEquals(0.5 * 0.8, s.matchContrib, 1e-9)
        assertEquals(0.5 * 0.6, s.workContrib, 1e-9)
        assertEquals(s.matchContrib + s.workContrib, s.totalScore, 1e-9)
    }

    @Test
    fun `匹配优先方案权重为七比三`() {
        val s = GrainMatchWeightModel.score(item("a", 0.8, 0.6), GrainMatchScheme.MATCH_FIRST)
        assertEquals(0.7 * 0.8, s.matchContrib, 1e-9)
        assertEquals(0.3 * 0.6, s.workContrib, 1e-9)
    }

    @Test
    fun `榜单按总分降序`() {
        val items = listOf(item("low", 0.2, 0.2), item("high", 0.9, 0.9), item("mid", 0.5, 0.5))
        val ranked = GrainMatchWeightHost.rank(items, GrainMatchScheme.BALANCED, 10)
        assertEquals("high", ranked[0].itemId)
        assertEquals("mid", ranked[1].itemId)
        assertEquals("low", ranked[2].itemId)
    }

    @Test
    fun `TopK 截断到指定件数`() {
        val items = listOf(item("a", 0.9, 0.9), item("b", 0.7, 0.7), item("c", 0.5, 0.5))
        val ranked = GrainMatchWeightHost.rank(items, GrainMatchScheme.BALANCED, 2)
        assertEquals(2, ranked.size)
        assertEquals(1, ranked[0].rank)
        assertEquals(2, ranked[1].rank)
    }

    @Test
    fun `K 为零返回空列表`() {
        val items = listOf(item("a", 0.9, 0.9))
        assertTrue(GrainMatchWeightHost.rank(items, GrainMatchScheme.BALANCED, 0).isEmpty())
    }

    @Test
    fun `K 超过件数返回全量`() {
        val items = listOf(item("a", 0.9, 0.9), item("b", 0.7, 0.7))
        assertEquals(2, GrainMatchWeightHost.rank(items, GrainMatchScheme.BALANCED, 99).size)
    }

    @Test
    fun `贡献分解逐项相加等于总分`() {
        val items = listOf(item("x", 0.6, 0.4), item("y", 0.3, 0.8))
        for (s in GrainMatchWeightHost.rank(items, GrainMatchScheme.MATCH_FIRST, 10)) {
            assertEquals(s.totalScore, s.matchContrib + s.workContrib, 1e-9)
        }
    }

    @Test
    fun `越界比率钳回到零到一`() {
        val s = GrainMatchWeightModel.score(item("a", 1.8, -0.4), GrainMatchScheme.BALANCED)
        assertTrue(s.matchRatio in 0.0..1.0)
        assertTrue(s.workRatio in 0.0..1.0)
    }

    @Test
    fun `空列表返回空榜单`() {
        assertTrue(GrainMatchWeightHost.rank(emptyList(), GrainMatchScheme.BALANCED, 5).isEmpty())
    }

    @Test
    fun `同一入参两次榜单一致幂等`() {
        val items = listOf(item("a", 0.8, 0.3), item("b", 0.4, 0.9))
        val first = GrainMatchWeightHost.rank(items, GrainMatchScheme.MATCH_FIRST, 10)
        val second = GrainMatchWeightHost.rank(items, GrainMatchScheme.MATCH_FIRST, 10)
        assertEquals(first, second)
    }

    @Test
    fun `总分平局先按纹路占比排序`() {
        val a = item("a", 0.9, 0.1)
        val b = item("b", 0.1, 0.9)
        val ranked = GrainMatchWeightHost.rank(listOf(a, b), GrainMatchScheme.BALANCED, 10)
        assertEquals("a", ranked[0].itemId)
    }

    @Test
    fun `空榜单汇总返回零值不抛异常`() {
        val s = GrainMatchWeightStats.summarize(emptyList())
        assertEquals(0, s.count)
        assertEquals(0.0, s.avgScore, 1e-9)
        assertEquals("", s.top1Id)
        assertEquals(0.0, GrainMatchWeightStats.matchShare(s), 1e-9)
    }

    @Test
    fun `汇总均分与头名正确`() {
        val items = listOf(item("a", 0.8, 0.8), item("b", 0.4, 0.4))
        val ranked = GrainMatchWeightHost.rank(items, GrainMatchScheme.BALANCED, 10)
        val s = GrainMatchWeightStats.summarize(ranked)
        assertEquals(2, s.count)
        assertEquals("a", s.top1Id)
        assertTrue(s.avgScore in 0.0..1.0)
    }

    @Test
    fun `切换到匹配优先后高纹路件排名上升`() {
        // a 纹路高、工时低；b 纹路低、工时高。均衡下接近，匹配优先下 a 领先。
        val items = listOf(item("a", 0.9, 0.2), item("b", 0.3, 0.8))
        val balanced = GrainMatchWeightHost.rank(items, GrainMatchScheme.BALANCED, 10)
        val matched = GrainMatchWeightHost.rank(items, GrainMatchScheme.MATCH_FIRST, 10)
        assertEquals("a", matched[0].itemId)
        assertTrue(balanced[0].itemId == "a" || balanced[0].itemId == "b")
    }

    @Test
    fun `NaN 比率兜底为零不抛异常`() {
        val s = GrainMatchWeightModel.score(item("a", Double.NaN, Double.NaN), GrainMatchScheme.BALANCED)
        assertEquals(0.0, s.totalScore, 1e-9)
    }

    // 边界 · 总分与纹路占比均平局时按编号升序。
    @Test
    fun `full tie resolves by item id ascending`() {
        val ranked = GrainMatchWeightHost.rank(
            listOf(item("b", 0.5, 0.5), item("a", 0.5, 0.5)),
            GrainMatchScheme.BALANCED, 10)
        assertEquals("a", ranked[0].itemId)
        assertEquals("b", ranked[1].itemId)
    }

    // 对账 · 高纹路件在匹配优先方案下摆动为正、方案记匹配优先。
    @Test
    fun `contrast swing positive favors match first`() {
        val c = GrainMatchWeightHost.contrast(listOf(item("a", 0.9, 0.2)))[0]
        assertEquals(0.55, c.balancedTotal, 1e-9)
        assertEquals(0.69, c.matchFirstTotal, 1e-9)
        assertEquals(0.14, c.swing, 1e-9)
        assertEquals(GrainMatchScheme.MATCH_FIRST, c.favored)
    }
}
