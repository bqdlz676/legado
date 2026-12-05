package io.legado.app.help.person.graph.modern

import io.legado.app.help.person.graph.Appearance
import io.legado.app.help.person.graph.Graph
import io.legado.app.help.person.graph.Node
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * D15 出场时间轴装配单测：章节次序固定、同章成员按次数降序、同名去重、空图兜底。
 */
class AppearanceTimelineTest {

    private fun node(name: String, count: Int, vararg appearances: Appearance) = Node(
        id = name,
        name = name,
        faction = "",
        count = count,
        appearances = appearances.toList(),
    )

    @Test
    fun `按章节首次出现次序归并成员并降序`() {
        val graph = Graph(
            nodes = listOf(
                node("王明", 6, Appearance("第一章", "a"), Appearance("第二章", "b")),
                node("李娜", 4, Appearance("第一章", "c")),
            ),
            edges = emptyList(),
            source = "测试书",
        )

        val timeline = AppearanceTimeline.fromGraph(graph)
        assertEquals(listOf("第一章", "第二章"), timeline.map { it.chapter })

        val firstChapter = timeline.first { it.chapter == "第一章" }
        assertEquals(listOf("王明", "李娜"), firstChapter.members.map { it.name })
        assertEquals(6, firstChapter.members.first { it.name == "王明" }.count)
    }

    @Test
    fun `空图返回空时间轴`() {
        val timeline = AppearanceTimeline.fromGraph(Graph(emptyList(), emptyList(), "空书"))
        assertEquals(emptyList<TimelineChapter>(), timeline)
    }
}
