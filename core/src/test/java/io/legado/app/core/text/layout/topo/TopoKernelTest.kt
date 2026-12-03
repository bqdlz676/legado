package io.legado.app.core.text.layout.topo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 依赖拓扑自检内核单测：自环、空包名、权重钳制、重复边去重取大、未知包零度、
 * 空图、三节点环检出与字典序规整、无环、超上限截断、孤儿判定与同分稳定排序、
 * 统计对账。纯 JVM 夹具，不读资产、不联网，不引用兄弟包。
 */
class TopoKernelTest {

    private fun edge(from: String, to: String, weight: Int = 1) =
        ImportEdge.create(from, to, weight)

    // ① 自环边标 selfEdge，且不算 invalid。
    @Test
    fun `self edge flagged selfEdge`() {
        val e = edge("a", "a")
        assertTrue(e.selfEdge)
        assertFalse(e.invalid)
    }

    // ② 任一端包名为空（含纯空白）判 invalid。
    @Test
    fun `blank package name judged invalid`() {
        assertTrue(edge("", "b").invalid)
        assertTrue(edge("a", "").invalid)
        assertTrue(edge("a", "   ").invalid)
        assertFalse(edge("a", "b").invalid)
    }

    // ③ weight ≤0 钳到 1 并标 clamped；正权重不标。
    @Test
    fun `non positive weight clamped to one and flagged`() {
        val zero = edge("a", "b", 0)
        assertTrue(zero.clamped)
        assertEquals(1, zero.weight)

        val negative = edge("a", "b", -4)
        assertTrue(negative.clamped)
        assertEquals(1, negative.weight)

        val positive = edge("a", "b", 3)
        assertFalse(positive.clamped)
        assertEquals(3, positive.weight)
    }

    // ④ 重复边去重，保留最大 weight。
    @Test
    fun `duplicate edges deduped keeping max weight`() {
        val graph = DepGraph.build(
            listOf(edge("a", "b", 2), edge("a", "b", 5), edge("a", "b", 1)),
        )
        assertEquals(1, graph.edgeCount)
        assertEquals(5, graph.edgeWeight("a", "b"))
        assertEquals(1, graph.outDegree("a"))
        assertEquals(1, graph.inDegree("b"))
    }

    // ⑤ 未知包入度 / 出度返 0，不抛。
    @Test
    fun `unknown package degree zero`() {
        val graph = DepGraph.build(listOf(edge("a", "b")))
        assertEquals(0, graph.inDegree("ghost"))
        assertEquals(0, graph.outDegree("ghost"))
        assertTrue(graph.neighbors("ghost").isEmpty())
    }

    // ⑥ 空图标 empty，包数边数皆 0。
    @Test
    fun `empty graph flagged empty`() {
        val graph = DepGraph.build(emptyList())
        assertTrue(graph.empty)
        assertEquals(0, graph.packageCount)
        assertEquals(0, graph.edgeCount)
        assertTrue(graph.packages().isEmpty())

        val stats = TopoStats.build(emptyList())
        assertTrue(stats.empty)
        assertEquals(0, stats.packageCount)
        assertEquals(0, stats.edgeCount)
        assertNull(stats.maxInDegreePkg)
    }

    // ⑦ 三节点环被检出，环内包名按字典序规整。
    @Test
    fun `three node cycle detected with sorted names`() {
        val graph = DepGraph.build(listOf(edge("a", "b"), edge("b", "c"), edge("c", "a")))
        val result = CycleResult.find(graph)
        assertFalse(result.acyclic)
        assertEquals(1, result.cycles.size)
        assertEquals(listOf("a", "b", "c"), result.cycles.first())
    }

    // ⑧ 无环图标 acyclic，环表为空。
    @Test
    fun `acyclic graph flagged acyclic`() {
        val graph = DepGraph.build(listOf(edge("a", "b"), edge("b", "c")))
        val result = CycleResult.find(graph)
        assertTrue(result.acyclic)
        assertTrue(result.cycles.isEmpty())
    }

    // ⑨ 环数超上限截断并标 capped。
    @Test
    fun `cycles over cap truncated and flagged capped`() {
        val edges = listOf(
            edge("a", "b"), edge("b", "a"),
            edge("c", "d"), edge("d", "c"),
            edge("e", "f"), edge("f", "e"),
        )
        val graph = DepGraph.build(edges)
        val result = CycleResult.find(graph, maxCycles = 2)
        assertTrue(result.capped)
        assertEquals(2, result.cycles.size)
        assertFalse(result.acyclic)
    }

    // ⑩ 入度 0 且无外部调用方判 orphan；同分按包名字典序稳定；外部调用方传 null / 空表不抛。
    @Test
    fun `orphan detection and stable tie by package name`() {
        val graph = DepGraph.build(listOf(edge("p", "q"), edge("r", "s"), edge("u", "t")))

        val nullCallers = WiringRank.rank(graph, null)
        assertEquals(3, nullCallers.orphanCount)

        val rank = WiringRank.rank(graph, mapOf("s" to 1))
        assertEquals(3, rank.orphanCount)
        // s：入度 1 + 外部 1 = 2，居首；q 与 t 同 1 分，字典序 q 先于 t。
        assertEquals("s", rank.ranked[0].pkg)
        assertEquals("q", rank.ranked[1].pkg)
        assertEquals("t", rank.ranked[2].pkg)
        val orphans = rank.ranked.filter { it.orphan }.map { it.pkg }
        assertEquals(listOf("p", "r", "u"), orphans)
    }

    // ⑪ 统计与输入一致：包数、边数、三类标记次数、环数、孤儿数、最大入度包名。
    @Test
    fun `stats reconcile with input`() {
        val edges = listOf(
            edge("base", "ui", 3),
            edge("ui", "feat", 2),
            edge("self", "self", 1),
            edge("", "x", 1),
            edge("a", "b", 0),
            edge("c", "d", -2),
        )
        val stats = TopoStats.build(edges)
        assertEquals(7, stats.packageCount)
        assertEquals(4, stats.edgeCount)
        assertFalse(stats.empty)
        assertEquals(1, stats.selfEdgeCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(2, stats.clampedCount)
        assertTrue(stats.acyclic)
        assertEquals(0, stats.cycleCount)
        assertEquals(3, stats.orphanCount)
        assertEquals("b", stats.maxInDegreePkg)
    }
}
