package io.legado.app.help.person.graph.modern

import io.legado.app.help.person.graph.Graph

/**
 * D15 出场时间轴装配 · 纯函数：把图谱节点的出场段落按章节归并成时间轴清单，
 * 供既有竖线时间轴组件（`ui/components/Timeline.kt`）换数据渲染；本件不绘节点、不排布局。
 *
 * 口径：章节顺序按节点 `appearances` 首次出现的次序固定；同章成员按出场次数降序、
 * 同名去重；节点未登记出场段落的不入任何章节。空图返回空清单，不造占位章节。
 */

/** 时间轴成员：人名 + 出场次数（沿用节点 count 口径）。 */
data class TimelineMember(
    val name: String,
    val count: Int,
)

/** 一个章节的出场清单：章节标题 + 本章成员。 */
data class TimelineChapter(
    val chapter: String,
    val members: List<TimelineMember>,
)

object AppearanceTimeline {

    /**
     * 从 [Graph] 装配出场时间轴。
     *
     * @return 按章节首次出现次序排列的时间轴；无出场段落时为空清单。
     */
    fun fromGraph(graph: Graph): List<TimelineChapter> {
        if (graph.nodes.isEmpty()) return emptyList()

        // 章节 → 成员计数；章节次序取首次遇到该章的节点遍历序。
        val chapterOrder = LinkedHashSet<String>()
        val byChapter = LinkedHashMap<String, MutableMap<String, Int>>()

        for (node in graph.nodes) {
            for (appearance in node.appearances) {
                chapterOrder.add(appearance.chapter)
                val members = byChapter.getOrPut(appearance.chapter) { LinkedHashMap() }
                members[node.name] = (members[node.name] ?: 0) + node.count
            }
        }

        return chapterOrder.map { chapter ->
            val members = byChapter[chapter].orEmpty()
                .entries
                .sortedWith(
                    compareByDescending<Map.Entry<String, Int>> { it.value }
                        .thenBy { it.key },
                )
                .map { TimelineMember(it.key, it.value) }
            TimelineChapter(chapter, members)
        }
    }
}
