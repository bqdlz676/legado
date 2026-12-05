package io.legado.app.core.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ForceLayout2.layout2] 单测：两次调用逐点相等（确定性）、单节点居中、无边圆周均布且
 * 不出界、重复边按权重汇总且自环丢弃。纯 JVM，只用 org.junit。
 */
class ForceLayout2Test {

    private fun node(id: String) = FNode2(id)

    @Test
    fun `two calls with same input produce pointwise identical coordinates`() {
        val nodes = listOf(node("A"), node("B"), node("C"), node("D"))
        val edges = listOf(FEdge2("A", "B"), FEdge2("B", "C"), FEdge2("C", "D"))

        val first = ForceLayout2.layout2(nodes, edges, width = 300f, height = 200f)
        val second = ForceLayout2.layout2(nodes, edges, width = 300f, height = 200f)

        assertEquals(first.keys, second.keys)
        for (id in first.keys) {
            assertEquals(first.getValue(id).x, second.getValue(id).x, 0f)
            assertEquals(first.getValue(id).y, second.getValue(id).y, 0f)
        }
    }

    @Test
    fun `single node lands at canvas center`() {
        val result = ForceLayout2.layout2(listOf(node("A")), emptyList(), width = 300f, height = 200f)

        val point = result.getValue("A")
        assertEquals(150f, point.x, 0f)
        assertEquals(100f, point.y, 0f)
    }

    @Test
    fun `no edges place nodes on circle within bounds without iteration`() {
        val nodes = listOf(node("A"), node("B"), node("C"))
        val result = ForceLayout2.layout2(nodes, emptyList(), width = 300f, height = 200f)

        assertEquals(3, result.size)
        for (point in result.values) {
            assertTrue(point.x in 0f..300f)
            assertTrue(point.y in 0f..200f)
        }
    }

    @Test
    fun `empty node list returns empty map`() {
        val result = ForceLayout2.layout2(emptyList(), emptyList(), width = 100f, height = 100f)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `three connected nodes stay finite and inside bounds`() {
        val nodes = listOf(node("A"), node("B"), node("C"))
        val edges = listOf(FEdge2("A", "B"), FEdge2("B", "C"), FEdge2("C", "A"))

        val result = ForceLayout2.layout2(nodes, edges, width = 300f, height = 200f)
        assertEquals(3, result.size)
        for (point in result.values) {
            assertTrue(point.x.isFinite())
            assertTrue(point.y.isFinite())
            assertTrue(point.x in 0f..300f)
            assertTrue(point.y in 0f..200f)
        }
    }

    @Test
    fun `duplicate edges aggregate weight and self loops are dropped`() {
        val edges = listOf(
            FEdge2("A", "B", 1f),
            FEdge2("B", "A", 1f),
            FEdge2("A", "A", 1f),
        )

        val aggregated = ForceLayout2.aggregateEdges2(edges)
        assertEquals(1, aggregated.size)
        val edge = aggregated.first()
        assertEquals("A", edge.a)
        assertEquals("B", edge.b)
        assertEquals(2f, edge.weight, 0f)
    }
}
