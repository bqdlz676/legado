package io.legado.app.ui.tool.marx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D18 概念地图数据映射验收：复用 D14 Node/Edge/Graph；悬空后继边挡下不进图。
 * 规格：D18 ②；复用边界 F-10（只换数据，不改渲染代码）。
 */
class MarxConceptGraphTest {

    private fun concept(
        id: String,
        label: String,
        work: String,
        next: List<String> = emptyList(),
        prev: List<String> = emptyList(),
        firstYear: Int? = 1844,
    ) = MarxConcept(
        id = id,
        label = label,
        firstYear = firstYear,
        work = work,
        excerpt = "摘录",
        predecessors = prev,
        successors = next,
        source = "S1",
        license = "PD",
    )

    @Test
    fun `节点与前驱后继边映射到 D14 图谱`() {
        val result = MarxConceptGraph.build(
            listOf(
                concept("alienation", "异化劳动", "1844 手稿", next = listOf("practice")),
                concept("practice", "实践", "关于费尔巴哈的提纲", prev = listOf("alienation")),
            )
        )

        assertEquals(2, result.graph.nodes.size)
        assertEquals(1, result.graph.edges.size)
        val edge = result.graph.edges.single()
        assertEquals("alienation", edge.source)
        assertEquals("practice", edge.target)
        assertEquals("前驱→后继", edge.label)
        assertEquals(0, result.danglingEdges)
    }

    @Test
    fun `指向不存在概念的悬空后继边被挡下并计数`() {
        val result = MarxConceptGraph.build(
            listOf(
                concept("a", "概念甲", "著作甲", next = listOf("ghost")),
            )
        )

        assertEquals(1, result.graph.nodes.size)
        assertTrue(result.graph.edges.isEmpty())
        assertEquals(1, result.danglingEdges)
    }

    @Test
    fun `概念按首提年份升序分组 缺年份落待考桶排末尾`() {
        val grouped = MarxConceptGraph.groupByYear(
            listOf(
                concept("b", "概念乙", "著作乙", firstYear = 1867),
                concept("a", "概念甲", "著作甲", firstYear = 1844),
                concept("n", "概念丙", "著作丙", firstYear = null),
            )
        )

        assertEquals(listOf(1844, 1867, null), grouped.keys.toList())
        assertEquals("概念甲", grouped.getValue(1844).single().label)
        assertEquals("概念乙", grouped.getValue(1867).single().label)
        assertEquals("概念丙", grouped.getValue(null).single().label)
    }

    @Test
    fun `prev 回链不重复生成反向边`() {
        val result = MarxConceptGraph.build(
            listOf(
                concept("x", "概念 X", "著作 X", next = listOf("y")),
                concept("y", "概念 Y", "著作 Y", prev = listOf("x")),
            )
        )
        assertEquals(1, result.graph.edges.size)
    }
}
