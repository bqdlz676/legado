package io.legado.app.help.person.ner

import io.legado.app.help.person.graph.Appearance
import io.legado.app.help.person.graph.Edge
import io.legado.app.help.person.graph.Graph
import io.legado.app.help.person.graph.Node

/**
 * KNOW-NER-01 · 现代文 NER 分层模型（纯 JVM，不依赖 Android Context / Compose）。
 *
 * 分层口径（总规格 §6.1 KNOW-NER-01）：
 * - [LEAD] 主角：出场章节占比 > 30%；
 * - [SUPPORTING] 重要配角：出场章节占比 > 10%；
 * - [MINOR] 路人：出场 ≤ 3 次，或占比 ≤ 10%，不进关系图。
 *
 * 与古籍链路共用图谱出口：[NerGraph.toLegacyGraph] 映射到 `help.person.graph.Graph`，
 * 力导向图 / 气泡 / 时间轴三条出口吃同一套结构，不另起第二套图谱模型。
 */
enum class NerTier(val wire: String, val label: String, val inGraph: Boolean) {
    LEAD("lead", "主角", true),
    SUPPORTING("supporting", "重要配角", true),
    MINOR("minor", "路人", false);
}

/** 一次出场：章节标题 + 正文截取段（与古籍链路 [Appearance] 同构）。 */
data class NerAppearance(
    val chapter: String,
    val text: String,
)

/**
 * NER 节点。
 *
 * @param tier 主角 / 配角 / 路人分层；路人不进图
 * @param hits 全文命中次数（段内计次）
 * @param chapterCount 出场章节数；占比 = chapterCount / 总章数
 * @param ratio 出场章节占比，0..1
 */
data class NerNode(
    val id: String,
    val name: String,
    val tier: NerTier,
    val hits: Int,
    val chapterCount: Int,
    val ratio: Double,
    val appearances: List<NerAppearance>,
    val identity: String = "",
)

/**
 * NER 共现边。
 *
 * @param relation 关系类型标签（爱慕 / 仇怨 / 敌对 / 救助 / 追求 / 求婚 / 背叛 / 陷害 / 保护 / 照顾 / 同现…）
 * @param hostile 是否敌对关系（供朱砂虚线样式契约收口，见 EnmityStyle）
 */
data class NerEdge(
    val source: String,
    val target: String,
    val weight: Int,
    val relation: String,
    val hostile: Boolean,
    val chapters: List<String>,
)

/** 整本抽取结论：节点 + 边 + 书名；空态由 [emptyMessage] 收口。 */
data class NerGraph(
    val nodes: List<NerNode>,
    val edges: List<NerEdge>,
    val source: String,
    /** NER 失败 / 无人物章节的空态卡文案；有节点时为空串。 */
    val emptyMessage: String = "",
) {
    companion object {
        /** 空态占位：缺章节 / 抽不出人时回落，不抛穿透、不塞假人。 */
        fun empty(bookName: String, message: String = "本章未识别到人物"): NerGraph =
            NerGraph(emptyList(), emptyList(), bookName, message)
    }

    /** 是否为空态：无节点即空，宿主据此挂空态卡。 */
    val isEmpty: Boolean get() = nodes.isEmpty()

    /** 映射到古籍共用图谱模型；路人节点与边不参与出图。 */
    fun toLegacyGraph(): Graph {
        val legacyNodes = nodes.map { n ->
            Node(
                id = n.id,
                name = n.name,
                faction = n.tier.label,
                count = n.hits,
                appearances = n.appearances.map { Appearance(it.chapter, it.text) },
                identity = n.identity,
            )
        }
        val legacyEdges = edges.map { e ->
            Edge(
                source = e.source,
                target = e.target,
                weight = e.weight,
                label = e.relation,
                chapters = e.chapters,
            )
        }
        return Graph(legacyNodes, legacyEdges, source)
    }
}
