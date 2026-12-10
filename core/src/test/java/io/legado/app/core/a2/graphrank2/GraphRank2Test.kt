package io.legado.app.core.a2.graphrank2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 关系图 PageRank 打分单测：锁定均分初值、入边传递、悬空回补、收敛判据、
 * 权重 / 平行边 / 自环口径、参数钳制与非法输入兜底。纯 JVM，仅 junit 与同包类型。
 */
class GraphRank2Test {

    private fun node(id: String, weight: Double = 1.0) = GraphNode(id, weight)
    private fun edge(from: String, to: String, weight: Double = 1.0) = GraphEdge(from, to, weight)

    // —— 正例 ——

    @Test
    fun `empty node list is invalid`() {
        // 断言①：空图判非法，分行为空，不除零；空记录器快照等于 Empty 基线。
        val result = GraphRanker.rank(nodes = emptyList(), edges = emptyList())
        assertTrue(result.invalid)
        assertTrue(result.ranks.isEmpty())
        val recorder = GraphRankStats2Recorder()
        assertEquals(GraphRankStats2.Empty, recorder.snapshot())
    }

    @Test
    fun `single node scores full rank`() {
        // 断言②：孤立单节点得分 1.0，首轮即收敛。
        val result = GraphRanker.rank(nodes = listOf(node("A")), edges = emptyList())
        assertFalse(result.invalid)
        assertEquals(1, result.ranks.size)
        assertEquals(1.0, result.ranks[0].score, 1e-9)
        assertTrue(result.converged)
    }

    @Test
    fun `two mutually linked nodes split rank evenly`() {
        // 断言③：互链两节点得分各约 0.5。
        val result = GraphRanker.rank(
            nodes = listOf(node("A"), node("B")),
            edges = listOf(edge("A", "B"), edge("B", "A")),
        )
        assertEquals(0.5, result.ranks.first { it.id == "A" }.score, 1e-9)
        assertEquals(0.5, result.ranks.first { it.id == "B" }.score, 1e-9)
    }

    @Test
    fun `heavily referenced node outranks low in degree`() {
        // 断言④：被两条边指向的节点 A，得分高于指向方 B。
        val result = GraphRanker.rank(
            nodes = listOf(node("A"), node("B"), node("C")),
            edges = listOf(edge("B", "A"), edge("C", "A")),
        )
        val a = result.ranks.first { it.id == "A" }.score
        val b = result.ranks.first { it.id == "B" }.score
        assertTrue(a > b)
    }

    @Test
    fun `converges before hitting max iterations`() {
        // 断言⑤：收敛时迭代数不超过上限，converged 为 true。
        val result = GraphRanker.rank(
            nodes = listOf(node("A"), node("B"), node("C")),
            edges = listOf(edge("B", "A"), edge("C", "A"), edge("A", "B")),
            maxIter = 50,
        )
        assertTrue(result.converged)
        assertTrue(result.iterations <= 50)
    }

    @Test
    fun `weighted edge tilts transfer toward heavier target`() {
        // 断言⑥：带权边按权重比例传递，被重边指向的 A 居首。
        val result = GraphRanker.rank(
            nodes = listOf(node("A"), node("B"), node("C")),
            edges = listOf(edge("B", "A", 2.0), edge("C", "A", 1.0)),
        )
        assertEquals("A", result.ranks[0].id)
    }

    @Test
    fun `dangling node keeps non zero score`() {
        // 断言⑦：悬空节点得分按均分回补后仍大于 0，不被清零。
        val result = GraphRanker.rank(
            nodes = listOf(node("A"), node("D")),
            edges = listOf(edge("A", "D")),
        )
        val d = result.ranks.first { it.id == "D" }
        assertTrue(d.score > 0.0)
        assertEquals(1, result.danglingCount)
    }

    // —— 边界 ——

    @Test
    fun `all dangling graph distributes uniformly`() {
        // 断言⑧：全部无出边时三节点均分，各约 1/3。
        val result = GraphRanker.rank(nodes = listOf(node("A"), node("B"), node("C")), edges = emptyList())
        result.ranks.forEach { assertEquals(1.0 / 3.0, it.score, 1e-9) }
    }

    @Test
    fun `parallel edges accumulate into out weight`() {
        // 断言⑨：两条平行边权重累加为出度权重，打分不重复计边。
        val result = GraphRanker.rank(
            nodes = listOf(node("A"), node("B")),
            edges = listOf(edge("B", "A", 0.5), edge("B", "A", 0.5)),
        )
        val a = result.ranks.first { it.id == "A" }.score
        val b = result.ranks.first { it.id == "B" }.score
        assertTrue(a > b)
    }

    @Test
    fun `self loop counts toward out degree`() {
        // 断言⑩：自环计入出度，节点不被判为悬空，得分 1.0。
        val result = GraphRanker.rank(nodes = listOf(node("A")), edges = listOf(edge("A", "A")))
        assertEquals(0, result.danglingCount)
        assertEquals(1.0, result.ranks[0].score, 1e-9)
    }

    @Test
    fun `isolated nodes receive base teleport score`() {
        // 断言⑪：无边两节点各得基础传送分 0.5。
        val result = GraphRanker.rank(nodes = listOf(node("A"), node("B")), edges = emptyList())
        result.ranks.forEach { assertEquals(0.5, it.score, 1e-9) }
    }

    @Test
    fun `damping out of range clamps and marks clamped`() {
        // 断言⑫：阻尼系数越界钳回合法区间，节点标记 CLAMPED，打分不抛异常。
        val high = GraphRanker.rank(nodes = listOf(node("A"), node("B")), edges = listOf(edge("A", "B")), damping = 1.5)
        assertTrue(high.ranks.all { it.mark == Mark2.CLAMPED })
        val low = GraphRanker.rank(nodes = listOf(node("A")), edges = emptyList(), damping = -0.2)
        assertEquals(Mark2.CLAMPED, low.ranks[0].mark)
    }

    @Test
    fun `iteration cap stops before convergence`() {
        // 断言⑬：链式传递首轮得分差仍大于容差，上限 1 时只跑一轮，converged 为 false。
        val result = GraphRanker.rank(
            nodes = listOf(node("A"), node("B"), node("C")),
            edges = listOf(edge("A", "B"), edge("B", "C")),
            maxIter = 1,
            tolerance = 1e-12,
        )
        assertEquals(1, result.iterations)
        assertFalse(result.converged)
    }

    @Test
    fun `scores sum to about one`() {
        // 断言⑭：归一化口径下全图得分和约等于 1.0。
        val result = GraphRanker.rank(
            nodes = listOf(node("A"), node("B"), node("C")),
            edges = listOf(edge("B", "A"), edge("C", "A"), edge("A", "C")),
        )
        val sum = result.ranks.sumOf { it.score }
        assertEquals(1.0, sum, 1e-9)
    }

    // —— 非法 / 兜底 ——

    @Test
    fun `blank ids dropped and duplicate id kept once`() {
        // 断言⑮：空白标识丢弃，重复标识只保留首次出现，分行数为 1。
        val result = GraphRanker.rank(
            nodes = listOf(node(""), node("A"), node("A")),
            edges = emptyList(),
        )
        assertEquals(1, result.ranks.size)
        assertEquals("A", result.ranks[0].id)
    }
}
