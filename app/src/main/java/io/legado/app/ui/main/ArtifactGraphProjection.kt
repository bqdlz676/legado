package io.legado.app.ui.main

import io.legado.app.help.artifact.ArtifactGraphEdge
import io.legado.app.help.artifact.ArtifactGraphQuery
import io.legado.app.help.artifact.ArtifactGraphQueryResult
import io.legado.app.help.artifact.ArtifactNeighborResult
import io.legado.app.help.artifact.GraphRelation
import io.legado.app.help.artifact.RelationKind
import io.legado.app.help.artifact.entry.ArtifactEntry

/**
 * X11 名物图谱接线投影（纯 JVM 折形件，与 [ArtifactRelationBridge] 同包）。
 *
 * 职责边界：
 * - 本层只把推断层已产出的名物-名物边折成 [ArtifactGraphQuery] 可消费的边快照，
 *   再收口邻居分桶（两跳 BFS）与逐级路径（最短路 BFS）结果为只读视图；
 *   不打分、不消歧、不重推关系、不算坐标、不联网、不内置种子表。
 * - 图谱句式登记键 [GraphRelation] 与推断层 [RelationKind] 不是同一枚举：本层显式做两边映射，
 *   未来新增推断类型未覆盖时返回 null，边不入快照，不猜句式、不默认归类。
 * - 纯 JVM：不 import Android / Compose 类型；快照残缺 / 查询异常全部收成 [ArtifactNeighborView.fallbackReason]
 *   或空路径清单，不外抛炸界面，不留空白态。
 *
 * 二阶影响：人物侧档案链路（D2 PersonDirectory）与本投影无交集；本层只服务名物-名物脉络上屏。
 */
object ArtifactGraphProjection {

    /** 邻居扩张跳数：对齐内核默认两跳（[ArtifactGraphQuery.DEFAULT_NEIGHBOR_HOPS]）；不向上调超内核上限。 */
    const val NEIGHBOR_HOPS: Int = ArtifactGraphQuery.DEFAULT_NEIGHBOR_HOPS

    /**
     * 推断关系类 → 图谱句式登记键名。未覆盖类型返回 null：该边不入快照，
     * 由调用方按「无句式可成句」丢弃，不在映射层兜底造键。
     */
    fun relationKey(kind: RelationKind): String? = when (kind) {
        RelationKind.SAME_REF -> GraphRelation.SAME_REF.name
        RelationKind.HYPERNYM -> GraphRelation.HYPERNYM.name
        RelationKind.CO_OCCURRENCE -> GraphRelation.CO_OCCUR.name
        RelationKind.CITATION -> GraphRelation.CITED.name
    }

    /** 图谱登记键 → 推断关系类；邻居桶回读中文 wire（[RelationKind.wire]）时反查用。未登记返回 null。 */
    fun kindOf(key: String): RelationKind? = when (key) {
        GraphRelation.SAME_REF.name -> RelationKind.SAME_REF
        GraphRelation.HYPERNYM.name -> RelationKind.HYPERNYM
        GraphRelation.CO_OCCUR.name -> RelationKind.CO_OCCURRENCE
        GraphRelation.CITED.name -> RelationKind.CITATION
        else -> null
    }

    /**
     * 装配图谱快照：节点 = 在册名物正名（trim 去空、按首见顺序去重）；
     * 边 = 推断链接经映射落成 [ArtifactGraphEdge]，方向沿用推断层 [RelationDirection]。
     * 端点 trim 后为空的链接丢弃；映射不上的类型丢弃，不造占位边。
     */
    fun buildSnapshot(
        entries: List<ArtifactEntry>,
        links: List<ArtifactRelationLink>,
    ): ArtifactGraphSnapshot {
        val nodes = entries
            .map { it.name.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        val edges = links.mapNotNull { link ->
            val key = relationKey(link.kind) ?: return@mapNotNull null
            val from = link.leftName.trim()
            val to = link.rightName.trim()
            if (from.isEmpty() || to.isEmpty()) return@mapNotNull null
            ArtifactGraphEdge(from, to, key, link.direction)
        }
        return ArtifactGraphSnapshot(nodes, edges)
    }

    /**
     * 锚点邻居聚合：交内核 [ArtifactGraphQuery.neighbors] 两跳 BFS，按首跳关系类型分桶。
     * 四态结果全部折成视图：Grouped 出桶；MissingNode / Isolated / InsufficientData 落兜底理由，
     * 桶为空清单；查询异常兜底「邻居遍历暂不可用」，不抛穿透。
     */
    fun neighborsOf(snapshot: ArtifactGraphSnapshot, anchor: String): ArtifactNeighborView = runCatching {
        when (val result = ArtifactGraphQuery.neighbors(snapshot.nodes, snapshot.edges, anchor.trim(), NEIGHBOR_HOPS)) {
            is ArtifactNeighborResult.Grouped -> ArtifactNeighborView(
                anchor = result.node,
                buckets = result.groups.map { bucket ->
                    ArtifactNeighborBucketView(
                        relationKey = bucket.relation,
                        relationWire = kindOf(bucket.relation)?.wire ?: bucket.relation,
                        neighbors = bucket.neighbors.map { ArtifactNeighborNodeView(it.name, it.hops) },
                    )
                },
                totalReached = result.totalReached,
                fallbackReason = null,
            )
            is ArtifactNeighborResult.MissingNode -> ArtifactNeighborView(anchor.trim(), emptyList(), 0, result.reason)
            is ArtifactNeighborResult.Isolated -> ArtifactNeighborView(anchor.trim(), emptyList(), 0, result.reason)
            is ArtifactNeighborResult.InsufficientData -> ArtifactNeighborView(anchor.trim(), emptyList(), 0, result.reason)
        }
    }.getOrElse {
        ArtifactNeighborView(anchor.trim(), emptyList(), 0, "邻居遍历暂不可用")
    }

    /**
     * 锚点出发的逐级路径：对池内其余在册名物逐条交 [ArtifactGraphQuery.findPath] 最短路 BFS。
     * Path / Paths 收成路径视图（并列最短路候选全量保留，内核已封顶 `MAX_PATH_CANDIDATES`）；
     * Disconnected / Isolated / InsufficientData 不落行，由调用方按空清单落兜底句；异常退空清单。
     */
    fun pathsFrom(snapshot: ArtifactGraphSnapshot, anchor: String): List<ArtifactPathView> = runCatching {
        val start = anchor.trim()
        snapshot.nodes.filter { it != start }.mapNotNull { target ->
            when (val result = ArtifactGraphQuery.findPath(snapshot.nodes, snapshot.edges, start, target)) {
                is ArtifactGraphQueryResult.Path -> ArtifactPathView(
                    target = result.steps.lastOrNull()?.to ?: target,
                    steps = result.steps.map { ArtifactPathStepView(it.from, it.relation, it.to, it.text) },
                    sentence = result.sentence,
                    length = result.steps.size,
                    candidates = emptyList(),
                )
                is ArtifactGraphQueryResult.Paths -> {
                    val primary = result.candidates.firstOrNull()
                    ArtifactPathView(
                        target = primary?.steps?.lastOrNull()?.to ?: target,
                        steps = primary?.steps?.map { ArtifactPathStepView(it.from, it.relation, it.to, it.text) } ?: emptyList(),
                        sentence = primary?.sentence ?: "",
                        length = primary?.length ?: 0,
                        candidates = result.candidates.map { candidate ->
                            ArtifactPathCandidateView(
                                steps = candidate.steps.map { ArtifactPathStepView(it.from, it.relation, it.to, it.text) },
                                sentence = candidate.sentence,
                                length = candidate.length,
                            )
                        },
                    )
                }
                else -> null
            }
        }
    }.getOrElse { emptyList() }
}

/** 图谱快照：节点正名清单 + 已推断登记边；只读，界面件不回写内核。 */
data class ArtifactGraphSnapshot(
    val nodes: List<String>,
    val edges: List<ArtifactGraphEdge>,
)

/** 锚点邻居视图：分桶结果 + 去重邻居总数；[fallbackReason] 非空时桶与邻居均为空。 */
data class ArtifactNeighborView(
    val anchor: String,
    val buckets: List<ArtifactNeighborBucketView>,
    val totalReached: Int,
    val fallbackReason: String?,
)

/** 一个关系类型桶：登记键 + 中文 wire + 该桶邻居条目（带回跳数）。 */
data class ArtifactNeighborBucketView(
    val relationKey: String,
    val relationWire: String,
    val neighbors: List<ArtifactNeighborNodeView>,
)

/** 邻居条目：名物正名 + 距锚点跳数；同桶内已按跳数 → 名确定性排序（内核口径）。 */
data class ArtifactNeighborNodeView(val name: String, val hops: Int)

/** 一条可达路径：终点 + 步序列 + 成句 + 长度（边数）；并列最短路候选另列。 */
data class ArtifactPathView(
    val target: String,
    val steps: List<ArtifactPathStepView>,
    val sentence: String,
    val length: Int,
    val candidates: List<ArtifactPathCandidateView>,
)

/** 并列最短路候选：步序列 + 成句 + 长度；主路径之外的备选链路。 */
data class ArtifactPathCandidateView(
    val steps: List<ArtifactPathStepView>,
    val sentence: String,
    val length: Int,
)

/** 路径一步：来路 + 关系登记键 + 去向 + 已渲染句式片段；整句由各步 text 串联（内核口径）。 */
data class ArtifactPathStepView(
    val from: String,
    val relation: String,
    val to: String,
    val text: String,
)
