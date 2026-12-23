package io.legado.app.help.artifact

import java.util.ArrayDeque
import java.util.LinkedHashMap

/**
 * 名物图谱 · 已推断关系边上的路径查询与邻居聚合（纯 JVM，A 段纯新增）。
 *
 * 分工边界：既有 [ArtifactRelationInference] 负责「推断新关系」（证据打分 / 同名消歧），
 * W36 `RelationGraphProjection`（core.globe）负责「几何投影」（坐标适配 / 聚簇 / 标签避让）；
 * 本层只在调用方注入的、已推断登记好的关系边快照上做最短路径查询、成句、邻居按类型分组、
 * 环路检测与截断。不打分、不消歧、不算坐标、不画画布；无状态、无 IO、不联网、不内置种子表。
 *
 * 纯 JVM：不 import Android / Compose / ui 包；边界全部进 sealed 结果，禁 null 兜底、
 * 禁静默降级、禁空白态。BFS 用显式队列 + 显式栈回溯，不用递归，防深图栈溢出。
 */
object ArtifactGraphQuery {

    /** 多路径候选保留上限：超出只截断展示清单，不丢弃报数（对齐推断层候选口径）。 */
    const val MAX_PATH_CANDIDATES: Int = 3

    /** 邻居聚合默认跳数：两跳内邻居入桶；可调参传入，下限 1。 */
    const val DEFAULT_NEIGHBOR_HOPS: Int = 2

    /** 单条路径最大跳数上限：前沿到此深度不再扩张，未达终点按「环路过长 / 路径过深」截断。 */
    const val MAX_PATH_HOPS: Int = 8

    /**
     * 求起点到终点的最短关系路径。判定顺序：快照合法性 → 起止端点登记 → 孤立端点 →
     * BFS 最短路 → Path / Paths；不可达按触顶 / 有环 / 无通路分 InsufficientData / Disconnected。
     *
     * @param nodes 节点正名清单（注入只读快照，不扫库表）。
     * @param edges 已推断登记的关系边；本层只消费，不重新推断。
     * @param start 起点正名，trim 后逐字比对，不做拼音 / 繁简 / 近义放宽。
     * @param end 终点正名。
     */
    fun findPath(
        nodes: List<String>,
        edges: List<ArtifactGraphEdge>,
        start: String,
        end: String,
    ): ArtifactGraphQueryResult {
        // ① 快照合法性：空节点名 / 空边表 / 边端点未登记 / 关系类型未登记，逐条显式分支。
        validateSnapshot(nodes, edges)?.let { return it }

        val nodeSet = nodes.map { it.trim() }.toSet()
        val startName = start.trim()
        val endName = end.trim()

        // ② 端点残缺：空串走数据不足；未登记走 Disconnected，理由区分起止。
        if (startName.isEmpty() || endName.isEmpty()) {
            return ArtifactGraphQueryResult.InsufficientData("起点或终点名为空串，无法查询关系路径")
        }
        if (startName !in nodeSet) {
            return ArtifactGraphQueryResult.Disconnected(startName, endName, "起点「$startName」未在节点表登记")
        }
        if (endName !in nodeSet) {
            return ArtifactGraphQueryResult.Disconnected(startName, endName, "终点「$endName」未在节点表登记")
        }

        val adjacency = buildAdjacency(edges)
        val incident = incidentNodes(edges)

        // ③ 孤立节点单列：端点在全部边（含仅入边）中都不出现才度为 0，不进 BFS，区别于「有边但走不通」。
        val connectedNodes = edges.flatMap { listOf(it.from.trim(), it.to.trim()) }.toSet()
        if (startName !in connectedNodes) {
            return ArtifactGraphQueryResult.Isolated(startName, "起点「$startName」不关联任何已登记关系边")
        }
        if (endName !in connectedNodes) {
            return ArtifactGraphQueryResult.Isolated(endName, "终点「$endName」不关联任何已登记关系边")
        }
        if (startName == endName) {
            return ArtifactGraphQueryResult.Disconnected(startName, endName, "起点与终点为同一节点，无跨节点关系路径")
        }

        // ④ BFS 最短路（显式队列，非递归）；父链按最短路层收集并列路径。
        val bfs = bfs(adjacency, startName, endName)

        if (!bfs.reached) {
            // ⑤ 不可达分流：触顶截断走 InsufficientData；组件耗尽有环记依据，无环走 Disconnected。
            if (bfs.depthExceeded) {
                return ArtifactGraphQueryResult.InsufficientData("路径超出最大跳数 $MAX_PATH_HOPS，疑似环路过长，已截断不再扩张")
            }
            val cycleNote = if (bfs.cycleDetected) "；组件内检出环路，但环路不指向终点" else ""
            return ArtifactGraphQueryResult.Disconnected(startName, endName, "两节点间无已登记关系通路$cycleNote")
        }

        // ⑥ 父链回溯最短路候选（显式栈，非递归）；确定性排序：长度升序 → 句式字典序。
        val rawPaths = reconstruct(endName, startName, bfs.parents)
        val candidates = rawPaths.map { links ->
            val steps = toSteps(links)
            PathCandidate(
                steps = steps,
                sentence = steps.joinToString("，") { it.text },
                length = steps.size,
            )
        }.sortedWith(compareBy({ it.length }, { it.sentence }))
            .take(MAX_PATH_CANDIDATES)

        return when (candidates.size) {
            0 -> ArtifactGraphQueryResult.InsufficientData("最短路父链回溯为空，快照与 BFS 结果不一致")
            1 -> ArtifactGraphQueryResult.Path(candidates.first().steps, candidates.first().sentence)
            else -> ArtifactGraphQueryResult.Paths(candidates)
        }
    }

    /**
     * 两跳内邻居聚合：从 [node] 起 BFS 扩 [maxHops] 跳，按首跳关系类型分桶，同桶带回跳数。
     * 排序确定性：关系键字典序 → 跳数 → 邻居名。边界：快照残缺 / 跳数 <1 → InsufficientData；
     * 未登记 → MissingNode；度 0 → Isolated。
     */
    fun neighbors(
        nodes: List<String>,
        edges: List<ArtifactGraphEdge>,
        node: String,
        maxHops: Int = DEFAULT_NEIGHBOR_HOPS,
    ): ArtifactNeighborResult {
        validateSnapshot(nodes, edges)?.let { return ArtifactNeighborResult.InsufficientData(it.reason) }
        if (maxHops < 1) {
            return ArtifactNeighborResult.InsufficientData("邻居跳数上限必须 ≥1，实际为 $maxHops")
        }

        val nodeSet = nodes.map { it.trim() }.toSet()
        val anchor = node.trim()
        if (anchor.isEmpty()) return ArtifactNeighborResult.MissingNode(anchor, "查询节点名为空串，无法聚合邻居")
        if (anchor !in nodeSet) return ArtifactNeighborResult.MissingNode(anchor, "节点「$anchor」未在节点表登记")

        val adjacency = buildAdjacency(edges)
        if (adjacency[anchor].isNullOrEmpty()) {
            return ArtifactNeighborResult.Isolated(anchor, "节点「$anchor」不关联任何已登记关系边")
        }

        val dist = LinkedHashMap<String, Int>()
        val firstRelation = LinkedHashMap<String, String>()
        val queue = ArrayDeque<String>()
        dist[anchor] = 0
        queue.addLast(anchor)

        // 显式队列逐层扩张；已入桶节点不重复入队，跨边只记环路信号不兜圈。
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val currentDist = dist[current] ?: 0
            if (currentDist >= maxHops) continue
            for (link in adjacency[current].orEmpty()) {
                val next = link.neighbor
                if (next == anchor || next in dist) continue
                dist[next] = currentDist + 1
                firstRelation[next] = link.edge.relation.trim()
                queue.addLast(next)
            }
        }

        val groups = firstRelation.entries
            .groupBy({ it.value }, { NeighborEntry(it.key, dist[it.key] ?: 0) })
            .toSortedMap()
            .map { (relation, entries) ->
                NeighborBucket(relation, entries.sortedWith(compareBy({ it.hops }, { it.name })))
            }

        return ArtifactNeighborResult.Grouped(anchor, groups, totalReached = dist.size - 1)
    }

    /**
     * 快照合法性逐条校验；通过返回 null，不通过返回 InsufficientData。抽出为路径 / 邻居共用入口闸。
     */
    private fun validateSnapshot(
        nodes: List<String>,
        edges: List<ArtifactGraphEdge>,
    ): ArtifactGraphQueryResult.InsufficientData? {
        val cleanedNodes = nodes.map { it.trim() }
        if (cleanedNodes.any { it.isEmpty() }) {
            return ArtifactGraphQueryResult.InsufficientData("节点表存在空名物条目，无法建图")
        }
        if (edges.isEmpty()) {
            return ArtifactGraphQueryResult.InsufficientData("边表为空，名物图谱尚无已推断关系边可走")
        }
        val nodeSet = cleanedNodes.toSet()
        for (edge in edges) {
            val from = edge.from.trim()
            val to = edge.to.trim()
            if (from.isEmpty() || to.isEmpty()) {
                return ArtifactGraphQueryResult.InsufficientData("存在两端为空的关系边，无法建图")
            }
            if (from !in nodeSet || to !in nodeSet) {
                return ArtifactGraphQueryResult.InsufficientData("关系边「$from → $to」指向未登记节点，快照不闭合")
            }
            if (GraphRelation.byKey(edge.relation.trim()) == null) {
                return ArtifactGraphQueryResult.InsufficientData("关系类型「${edge.relation.trim()}」未登记入图谱句式注册表")
            }
        }
        return null
    }

    /** 邻接表记录：到达节点 + 原边 + 已解析关系类型 + 是否逆边声明方向行走。 */
    private data class AdjLink(
        val neighbor: String,
        val edge: ArtifactGraphEdge,
        val relation: GraphRelation,
        val walkedReverse: Boolean,
    )

    /** 父链记录：来路节点 + 原边 + 已解析关系类型 + 行走方向；回溯成句用。 */
    private data class ParentLink(
        val prev: String,
        val edge: ArtifactGraphEdge,
        val relation: GraphRelation,
        val walkedReverse: Boolean,
    )

    /** BFS 出包：到达标志 + 距离表 + 父链表 + 环路检出 + 是否触顶截断。 */
    private data class BfsOutcome(
        val reached: Boolean,
        val dist: Map<String, Int>,
        val parents: Map<String, List<ParentLink>>,
        val cycleDetected: Boolean,
        val depthExceeded: Boolean,
    )

    /** 关联节点集合：入边 / 出边任一端在册即非孤立；孤立判定按度（双向），不看出度。 */
    private fun incidentNodes(edges: List<ArtifactGraphEdge>): Set<String> {
        val set = LinkedHashSet<String>()
        for (edge in edges) {
            set += edge.from.trim()
            set += edge.to.trim()
        }
        return set
    }

    /** 按方向展开邻接表：A_TO_B 顺向；B_TO_A 顺声明反向；MUTUAL 双向（逆向取 reverse 句式）。 */
    private fun buildAdjacency(edges: List<ArtifactGraphEdge>): Map<String, List<AdjLink>> {
        val adj = LinkedHashMap<String, MutableList<AdjLink>>()
        for (edge in edges) {
            val from = edge.from.trim()
            val to = edge.to.trim()
            // 入口校验已保证登记可解析；此处再取值，缺登记按不可达跳过而非裸抛。
            val relation = GraphRelation.byKey(edge.relation.trim()) ?: continue
            when (edge.direction) {
                RelationDirection.A_TO_B -> adj.getOrPut(from) { mutableListOf() }.add(AdjLink(to, edge, relation, false))
                RelationDirection.B_TO_A -> adj.getOrPut(to) { mutableListOf() }.add(AdjLink(from, edge, relation, false))
                RelationDirection.MUTUAL -> {
                    adj.getOrPut(from) { mutableListOf() }.add(AdjLink(to, edge, relation, false))
                    adj.getOrPut(to) { mutableListOf() }.add(AdjLink(from, edge, relation, true))
                }
            }
        }
        return adj.mapValues { it.value.toList() }
    }

    /**
     * 显式队列 BFS：距离表 + 父链表；跨边 / 自环检出环路信号；前沿触顶置 depthExceeded。
     * 不用递归：深图与环路场景递归回溯会栈溢出，队列与父链全部落在堆上。
     */
    private fun bfs(
        adjacency: Map<String, List<AdjLink>>,
        start: String,
        target: String,
    ): BfsOutcome {
        val dist = LinkedHashMap<String, Int>()
        val parents = LinkedHashMap<String, MutableList<ParentLink>>()
        val queue = ArrayDeque<String>()
        dist[start] = 0
        queue.addLast(start)

        var cycleDetected = false
        var depthExceeded = false
        var reached = false

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val currentDist = dist[current] ?: 0
            if (currentDist >= MAX_PATH_HOPS) {
                depthExceeded = true
                continue
            }
            for (link in adjacency[current].orEmpty()) {
                val next = link.neighbor
                if (next == current) {
                    cycleDetected = true
                    continue
                }
                val nextDist = currentDist + 1
                if (next in dist) {
                    // 跨层回边记环路信号；同层并列边补记父链以收集并列最短路。
                    cycleDetected = true
                    if (dist[next] == nextDist) {
                        parents.getOrPut(next) { mutableListOf() }
                            .add(ParentLink(current, link.edge, link.relation, link.walkedReverse))
                    }
                    continue
                }
                dist[next] = nextDist
                parents.getOrPut(next) { mutableListOf() }
                    .add(ParentLink(current, link.edge, link.relation, link.walkedReverse))
                queue.addLast(next)
                if (next == target) reached = true
            }
        }
        return BfsOutcome(reached, dist, parents, cycleDetected, depthExceeded)
    }

    /** 父链显式栈回溯：终点倒推到起点，产出起点 → 终点序边序列；候选封顶 MAX_PATH_CANDIDATES。 */
    private fun reconstruct(
        target: String,
        start: String,
        parents: Map<String, List<ParentLink>>,
    ): List<List<ParentLink>> {
        val results = mutableListOf<List<ParentLink>>()
        val stack = ArrayDeque<Pair<String, List<ParentLink>>>()
        stack.addLast(target to emptyList())
        while (stack.isNotEmpty() && results.size < MAX_PATH_CANDIDATES) {
            val (node, path) = stack.removeLast()
            if (node == start) {
                results += path
                continue
            }
            for (link in parents[node].orEmpty()) {
                stack.addLast(link.prev to listOf(link) + path)
            }
        }
        return results
    }

    /** 边序列转成句步：按行走方向取 direct / reverse 模板，{n} 替换为另一端名物。 */
    private fun toSteps(path: List<ParentLink>): List<PathStep> = path.map { link ->
        val self = link.prev
        val other = if (link.walkedReverse) link.edge.from.trim() else link.edge.to.trim()
        val template = if (link.walkedReverse) link.relation.reverse else link.relation.direct
        PathStep(self, link.edge.relation.trim(), other, "$self ${template.replace("{n}", other)}")
    }
}

/**
 * 已推断关系边（注入快照一行）。[relation] 取 [GraphRelation] 登记键名；
 * [direction] 复用推断层方向枚举：A_TO_B 顺向 / B_TO_A 声明反向 / MUTUAL 双向。
 */
data class ArtifactGraphEdge(
    val from: String,
    val to: String,
    val relation: String,
    val direction: RelationDirection = RelationDirection.A_TO_B,
)

/**
 * 图谱关系类型注册表：每种类型挂顺向 / 逆向两套句式模板，{n} 代指到达的另一端名物。
 * 未登记键由入口校验拦到 InsufficientData，不在成句期猜句式。
 */
enum class GraphRelation(
    /** 顺边声明方向行走时的句式模板。 */
    val direct: String,
    /** 逆边声明方向行走时的句式模板。 */
    val reverse: String,
) {
    /** 器 → 主：A 为 B 之器；逆向 主 → 器：A 藏 B。 */
    VESSEL("为 {n} 之器", "藏 {n}"),

    /** 主 → 器：A 持 B；逆向 器 → 主：A 持于 B。 */
    HELD("持 {n}", "持于 {n}"),

    /** 引者 → 被引：A 引证 B；逆向：A 为 B 所引证。 */
    CITED("引证 {n}", "为 {n} 所引证"),

    /** 共现：两侧对称，正反同句式。 */
    CO_OCCUR("与 {n} 共现", "与 {n} 共现"),

    /** 同指：两侧对称，正反同句式。 */
    SAME_REF("同指 {n}", "同指 {n}"),

    /** 下位 → 上位：A 隶属于 B；逆向 上位 → 下位：A 衍出 B。 */
    HYPERNYM("隶属于 {n}", "衍出 {n}"),
    ;

    companion object {
        /** 按登记键（枚举名）逐字反查；未登记返回 null，交上层走显式分支。 */
        fun byKey(key: String): GraphRelation? = entries.firstOrNull { it.name == key }
    }
}

/** 成句一步：来路 + 关系类型 + 去向 + 已渲染句式片段；整句由各步 text 用「，」串联。 */
data class PathStep(
    val from: String,
    val relation: String,
    val to: String,
    val text: String,
)

/** 一条候选路径：步序列 + 整句 + 长度（边数）；清单按长度排序后逐条回读。 */
data class PathCandidate(
    val steps: List<PathStep>,
    val sentence: String,
    val length: Int,
)

/** 路径查询结果（sealed 五态）：五种出口一一对应一条边界分支，禁 null、禁裸抛、禁静默降级。 */
sealed interface ArtifactGraphQueryResult {

    /** 唯一最短路：[steps] 边序列，[sentence] 串联成句。 */
    data class Path(
        val steps: List<PathStep>,
        val sentence: String,
    ) : ArtifactGraphQueryResult

    /** 并列最短路多条：[candidates] 前 [ArtifactGraphQuery.MAX_PATH_CANDIDATES] 条，逐条标长度。 */
    data class Paths(
        val candidates: List<PathCandidate>,
    ) : ArtifactGraphQueryResult

    /** 端点未登记 / 组件内无通路：[a] 起点、[b] 终点、[reason] 阻断依据。 */
    data class Disconnected(
        val a: String,
        val b: String,
        val reason: String,
    ) : ArtifactGraphQueryResult

    /** 孤立节点：已登记但度为 0；[node] 孤立节点，[reason] 依据。 */
    data class Isolated(
        val node: String,
        val reason: String,
    ) : ArtifactGraphQueryResult

    /** 数据 / 快照不足：边表空、边指向未知节点、类型未登记、环路过长截断等；[reason] 拒入依据。 */
    data class InsufficientData(
        val reason: String,
    ) : ArtifactGraphQueryResult
}

/** 邻居条目：名物正名 + 距锚点跳数；同桶内按跳数 → 名确定性排序。 */
data class NeighborEntry(
    val name: String,
    val hops: Int,
)

/** 一个关系类型桶：[relation] 登记键，[neighbors] 该类型下的邻居条目。 */
data class NeighborBucket(
    val relation: String,
    val neighbors: List<NeighborEntry>,
)

/** 邻居聚合结果（sealed 四态）：成功 Grouped；未登记 MissingNode；度 0 Isolated；残缺 InsufficientData。 */
sealed interface ArtifactNeighborResult {

    /** 聚合成功：[node] 锚点，[groups] 按类型分桶，[totalReached] 去重邻居总数。 */
    data class Grouped(
        val node: String,
        val groups: List<NeighborBucket>,
        val totalReached: Int,
    ) : ArtifactNeighborResult

    /** 查询节点未登记进节点表。 */
    data class MissingNode(
        val node: String,
        val reason: String,
    ) : ArtifactNeighborResult

    /** 锚点度为 0，无邻居可聚合。 */
    data class Isolated(
        val node: String,
        val reason: String,
    ) : ArtifactNeighborResult

    /** 快照残缺 / 参数非法；[reason] 拒入依据。 */
    data class InsufficientData(
        val reason: String,
    ) : ArtifactNeighborResult
}
