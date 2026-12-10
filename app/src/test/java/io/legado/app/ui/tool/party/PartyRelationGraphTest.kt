package io.legado.app.ui.tool.party

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D19 人物关系网数据映射验收：复用 D14 Node/Edge/Graph；悬空关系边挡下。
 * 规格：D19 ⑤；F-10 只换数据不改渲染。
 */
class PartyRelationGraphTest {

    @Test
    fun `核心圈与 L1 人物映射为图谱节点`() {
        val persons = listOf(
            PartyRelationPerson("mao", "毛泽东", core = true, note = "核心圈"),
            PartyRelationPerson("zhou", "周恩来", core = true, note = null),
            PartyRelationPerson("chen", "陈独秀", core = false, note = "L1"),
        )
        val edges = listOf(
            PartyRelationEdge("mao", "zhou", "战友", "S1"),
        )
        val result = PartyRelationGraph.build(persons, edges)

        assertEquals(3, result.graph.nodes.size)
        assertEquals("核心圈", result.graph.nodes.first { it.id == "mao" }.faction)
        assertEquals(1, result.graph.edges.size)
        val edge = result.graph.edges.single()
        assertEquals("mao", edge.source)
        assertEquals("zhou", edge.target)
        assertEquals("战友", edge.label)
        assertEquals(listOf("S1"), edge.chapters)
        assertEquals(0, result.danglingEdges)
    }

    @Test
    fun `端点不存在的悬空关系边挡下并计数`() {
        val persons = listOf(PartyRelationPerson("ma", "马克思", core = true, note = null))
        val edges = listOf(
            PartyRelationEdge("ma", "ghost", "师承", null),
        )
        val result = PartyRelationGraph.build(persons, edges)
        assertTrue(result.graph.edges.isEmpty())
        assertEquals(1, result.danglingEdges)
    }
}
