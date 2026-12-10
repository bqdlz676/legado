package io.legado.app.ui.tool.party

import io.legado.app.help.person.graph.Edge
import io.legado.app.help.person.graph.Graph
import io.legado.app.help.person.graph.Node

/**
 * D19 · 人物关系全景（清单 D19 ⑤：马恩列斯毛周刘邓陈核心关系网力导向图，
 * L1 手校 30 人 + CBDB 补）。
 *
 * 复用边界（F-10）：力模型 / Canvas / 交互归 D14 组件，本层只把人物与关系映射成
 * D14 既有 [Node] / [Edge] / [Graph] 数据，不造第二套力导向。CBDB 近现代覆盖度未核，
 * 仅作补充源，不进核心圈判定。
 */
object PartyRelationGraph {

    data class Result(
        val graph: Graph,
        val danglingEdges: Int,
    )

    fun build(
        persons: List<PartyRelationPerson>,
        edges: List<PartyRelationEdge>,
    ): Result {
        val knownIds = persons.map { it.id }.toSet()

        val nodes = persons.map { p ->
            Node(
                id = p.id,
                name = p.name,
                faction = if (p.core) "核心圈" else "L1",
                count = 1,
                appearances = emptyList(),
                identity = p.note.orEmpty(),
                lifeSpan = "",
                aliases = emptyList(),
            )
        }

        val relationEdges = mutableListOf<Edge>()
        var dangling = 0
        edges.forEach { e ->
            if (e.source !in knownIds || e.target !in knownIds) { dangling++; return@forEach }
            relationEdges.add(
                Edge(
                    source = e.source,
                    target = e.target,
                    weight = 1,
                    label = e.relation,
                    chapters = listOfNotNull(e.sourceRef),
                )
            )
        }

        return Result(Graph(nodes = nodes, edges = relationEdges, source = "cpc-relations"), dangling)
    }
}
