package io.legado.app.ui.tool.marx

import io.legado.app.help.person.graph.Appearance
import io.legado.app.help.person.graph.Edge
import io.legado.app.help.person.graph.Graph
import io.legado.app.help.person.graph.Node

/**
 * D18 · 概念地图（清单 D18 ②：力导向图，暖金圆环节点 + 铜色前驱→后继箭头；
 * 点节点 Sheet 展开首提年份 + 著作 + 原文 + 前后概念标签；右上角「时间」切双联视图）。
 *
 * 复用边界（F-10）：力导向布局 / Canvas 绘制 / 收敛截断归 D14 组件，本层只把概念条目
 * 映射成 D14 既有 [Node] / [Edge] / [Graph] 数据，不造第二套力导向、不引第三方图库。
 */
object MarxConceptGraph {

    /** 图谱结果 + 悬空边计数（指向不存在概念 id 的前驱→后继边被挡下，不进图）。 */
    data class Result(
        val graph: Graph,
        val danglingEdges: Int,
    )

    /**
     * 概念-时间双联视图（清单 D18 ②：右上角「时间」切换）：按首次提出年份升序分组。
     * 年份缺失的概念归入 null 桶，视图层标「年份待考」，不补编年份。纯函数，JVM 可测。
     */
    fun groupByYear(concepts: List<MarxConcept>): Map<Int?, List<MarxConcept>> =
        concepts.groupBy { it.firstYear }.toSortedMap(
            compareBy<Int?> { it ?: Int.MAX_VALUE }
        )

    fun build(concepts: List<MarxConcept>): Result {
        val knownIds = concepts.map { it.id }.toSet()

        val nodes = concepts.map { c ->
            Node(
                id = c.id,
                name = c.label,
                faction = "concept",
                count = 1,
                appearances = listOf(Appearance(chapter = c.work, text = c.excerpt.orEmpty())),
                identity = c.work,
                lifeSpan = c.firstYear?.let { "$it" }.orEmpty(),
                aliases = emptyList(),
            )
        }

        val edges = mutableListOf<Edge>()
        var dangling = 0
        concepts.forEach { c ->
            c.successors.forEach { successorId ->
                if (successorId !in knownIds) { dangling++; return@forEach }
                edges.add(
                    Edge(
                        source = c.id,
                        target = successorId,
                        weight = 1,
                        label = "前驱→后继",
                        chapters = listOf(c.work),
                    )
                )
            }
        }
        return Result(Graph(nodes = nodes, edges = edges, source = "marx-concepts"), dangling)
    }
}
