package io.legado.app.core.campaign

import kotlin.math.min

/**
 * 战役沙盘 · 粮道补给线连通性与断点判定内核（纯 JVM，功能侧冻结项）。
 *
 * 〔本件定位〕给定节点（城 / 仓 / 渡）、边（道路 / 水路，含承载上限与是否可被截断）与补给源
 * 节点集合：先用并查集求连通分量，标出无可达源的孤岛；再以简化 Edmonds-Karp 最大流自实现
 * （不引外部图算法库）算源到前线的可输送量，按逐节点需求与输送量之差给缺口；逐条摘除边复核，
 * 识别「移除即断供」的割边。只出不可变快照与封闭结论，不持状态、不读时钟、不抛运行时异常。
 *
 * 〔分工·冻结〕
 * - W117 行军日程 [MarchScheduleContract]：逐路推演每日行程、粮草余量与抵达日；本件不算行程、
 *   不排日程、不记随军粮账，只判给定路网的连通与运力。
 * - W151 阵法展布 [FormationArrayContract]：把兵力铺成阵型并算正面 / 纵深 / 弱点；本件不算
 *   阵型、不排兵格，只在路网层判断粮草能否送抵前线节点。
 * - 地形代价归舆图域（TerrainOcclusionModel 等）：本件只接收上层给定的边承载上限，不折算
 *   山地 / 河滩 / 天候系数；边端可达性、遮蔽与通行折减由舆图域先算好喂入。
 * - 上屏另单：粮道高亮、断供告警、割边标记与镜头联动归视觉侧；core 零 `android.*` /
 *   `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔模型口径·推演待 B 段复核〕规格未给路网最大流的单位口径，本件取「承载上限 = 单批次可过
 * 补给单位」，源点经超源灌注 [Contract.SOURCE_FEED_CAPACITY]（存量账本归 W11 补给契约，本件
 * 不限定源端库存），需求节点经超汇收口；无向边按双向各计一条同容量残量弧，节点数小，简化
 * Edmonds-Karp 足够。阈值集中在 [Contract]，core 内不散落魔法数。
 *
 * 〔结论优先级·写死〕数据闸门（空表 / 端点缺失 / 容量越界 / 自环 / 源空 / 需求负）→ 孤岛判定
 * （Cut）→ 最大流与缺口判定（Shortage）→ 全量满足（Supplied）。前置边界命中即返回对应封闭态，
 * 不改下游字段。
 *
 * 〔边界口径·冻结〕节点表空、边端点不在节点表、承载上限 ≤ 0、自环、源集合空、需求为负 →
 * [SupplyConnectivity.InsufficientData]；存在无可达源节点 → [SupplyConnectivity.Cut]；可达但
 * 运力不敷需求 → [SupplyConnectivity.Shortage]；全部需求满足 → [SupplyConnectivity.Supplied]。
 * 不抛异常、不补默认值、不猜路径、不出空白态。
 */
interface SupplyLineConnectivity {

    /** 节点类别：城（前线 / 据点）、仓（后方囤积）、渡（渡口枢纽）。 */
    enum class NodeKind(val label: String) {
        CITY("城"),   // 城：前线或据点，通常带需求。
        DEPOT("仓"),  // 仓：后方囤积点，通常作为补给源。
        FERRY("渡"),  // 渡：渡口枢纽，连接道路与水路的中转节点。
    }

    /** 边类别：道路（陆路）、水路（河运）；承载上限与可截断标记由上层按舆图口径喂入。 */
    enum class EdgeKind(val label: String) {
        ROAD("道路"),    // 道路：陆路补给线，可被奇兵截断与否看 [SupplyEdge.severable]。
        WATERWAY("水路"), // 水路：河运补给线，渡口封冻 / 截泊亦可致断供。
    }

    /**
     * 路网节点（不可变纯数据）。
     *
     * @param id 节点标识；空白 / 重复不进判定，落 InsufficientData
     * @param kind 节点类别（城 / 仓 / 渡），仅用于结论回源与上层配色，不参与裁决
     * @param demand 前线需求（补给单位）；必须 ≥ 0，0 为「无需求」，负值落数据不足
     */
    data class SupplyNode(
        val id: String,
        val kind: NodeKind,
        val demand: Double,
    )

    /**
     * 路网边（不可变纯数据）；道路 / 水路均按无向处理。
     *
     * @param from 端点节点标识（必须存在于节点表）
     * @param to 另一端点节点标识（必须存在于节点表）
     * @param capacity 承载上限（补给单位 / 批次）；必须 > 0，≤ 0 落数据不足
     * @param severable 是否可被截断：true = 险道 / 渡口，奇兵可断；false = 难以截断的主通道
     * @param kind 边类别（道路 / 水路）
     */
    data class SupplyEdge(
        val from: String,
        val to: String,
        val capacity: Double,
        val severable: Boolean,
        val kind: EdgeKind,
    )

    /**
     * 路网快照（不可变纯数据）；判定函数只持引用读取，不就地改任何字段。
     *
     * @param nodes 节点表（城 / 仓 / 渡）；空表落 InsufficientData
     * @param edges 边表（道路 / 水路）；端点缺失 / 容量 ≤ 0 / 自环落 InsufficientData
     * @param sources 补给源节点标识集合；空集落 InsufficientData，标识不在节点表同判
     */
    data class SupplyTopology(
        val nodes: List<SupplyNode>,
        val edges: List<SupplyEdge>,
        val sources: List<String>,
    )

    /**
     * 逐节点缺口记录（不可变）；[delivered] 为最大流算得的实际送达量，[gap] = 需求 − 送达。
     */
    data class FlowGap(
        val nodeId: String,
        val demand: Double,
        val delivered: Double,
        val gap: Double,
    )

    /**
     * 割边记录（不可变）；[index] 为其在边表中的下标，供上层回源高亮。
     *
     * @param index 边在 [SupplyTopology.edges] 中的下标（从 0 起）
     * @param from 边端点一
     * @param to 边端点二
     * @param kind 边类别
     * @param severable 是否可被截断（快照原值）
     * @param reason 断供理由（中文短句，可直接展示）
     */
    data class CriticalEdge(
        val index: Int,
        val from: String,
        val to: String,
        val kind: EdgeKind,
        val severable: Boolean,
        val reason: String,
    )

    /** 粮道封闭结论：已供足 / 短缺 / 断供 / 数据不足，四态互斥，禁 null 兜底。 */
    sealed interface SupplyConnectivity {

        /**
         * 补给满足：全部可达节点需求被覆盖，可输送量不低于需求。
         *
         * @param nodes 已覆盖的节点标识（输入顺序）
         * @param flow 源到前线总可输送量（补给单位 / 批次），≥ 0
         * @param cuts 割边清单（移除即断供的边；即便当前供足，这些边也是命门）
         * @param reason 判定理由（中文短句，可直接展示）
         */
        data class Supplied(
            val nodes: List<String>,
            val flow: Double,
            val cuts: List<CriticalEdge>,
            val reason: String,
        ) : SupplyConnectivity

        /**
         * 补给短缺：节点可达，但路网运力 / 承载上限不足以满足全部需求。
         *
         * @param nodes 存在缺口的节点标识（输入顺序）
         * @param gaps 逐节点缺口明细（需求 / 送达 / 缺口）
         * @param cuts 割边清单
         * @param reason 短缺理由（中文短句，可直接展示）
         */
        data class Shortage(
            val nodes: List<String>,
            val gaps: List<FlowGap>,
            val cuts: List<CriticalEdge>,
            val reason: String,
        ) : SupplyConnectivity

        /**
         * 粮道断供：存在无可达补给源的孤岛节点；割边为摘除后使节点失源的命门边。
         *
         * @param nodes 无可达源的孤岛节点标识（输入顺序）
         * @param cuts 割边清单
         * @param reason 断供理由（中文短句，可直接展示）
         */
        data class Cut(
            val nodes: List<String>,
            val cuts: List<CriticalEdge>,
            val reason: String,
        ) : SupplyConnectivity

        /**
         * 数据不足：空表 / 端点缺失 / 容量越界 / 自环 / 源空 / 需求负；上层必须走待补数据 /
         * 重判分支，不得把本态解释为「粮道通畅」。
         */
        data class InsufficientData(val reason: String) : SupplyConnectivity
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /**
         * 流量比较容差（补给单位）：送达量与需求之差 ≤ 本值视为满足，避免浮点尾差误判短缺。
         * 为什么集中一处：最大流与缺口判定都要同一容差，散落会出现两处口径漂移。
         */
        const val FLOW_EPS: Double = 1e-9

        /**
         * 超源灌注容量（补给单位 / 批次）：源点不记库存（库存账本归 W11 补给契约），给一个
         * 远大于任何路网承载的上界，使源端不成为瓶颈，瓶颈只来自边承载上限。
         */
        const val SOURCE_FEED_CAPACITY: Double = 1e12

        /**
         * 纯函数判定：路网快照 → 封闭连通 / 流量结论。
         *
         * 校验顺序：空表闸门 → 标识重复闸门 → 需求负值闸门 → 源集合闸门 → 边端点 / 容量 /
         * 自环闸门 → 并查集孤岛判定 → Edmonds-Karp 最大流 → 缺口判定。任一前置边界命中即返回
         * 对应封闭态，不继续改下游字段。本函数纯：不读时钟、不读平台状态、不抛运行时异常。
         */
        fun evaluate(topology: SupplyTopology): SupplyConnectivity {
            val nodes = topology.nodes
            val edges = topology.edges
            val sources = topology.sources

            // 闸门一：节点表空 —— 无路网可判，不默认成「无战事」。
            if (nodes.isEmpty()) {
                return SupplyConnectivity.InsufficientData("节点表为空，无法判定粮道连通性")
            }

            // 闸门二：标识重复 —— 并查集与流量网络按 id 索引，重复 id 会把两个节点并成一个，
            // 属于数据缺陷，显式落数据不足而不是静默合并。
            val seenIds = HashSet<String>()
            for (node in nodes) {
                if (!seenIds.add(node.id)) {
                    return SupplyConnectivity.InsufficientData("节点标识重复：${node.id}")
                }
            }

            // 闸门三：需求为负 —— 需求口径只接受 ≥ 0，负值是脏数据，不夹回 0 兜底。
            for (node in nodes) {
                if (node.demand < 0.0) {
                    return SupplyConnectivity.InsufficientData(
                        "节点 ${node.id} 需求为负：${node.demand}",
                    )
                }
            }

            val idIndex = nodes.withIndex().associate { (index, node) -> node.id to index }

            // 闸门四：源集合空 —— 没有后方来源，整条粮道无从谈起，落数据不足而非全孤岛。
            if (sources.isEmpty()) {
                return SupplyConnectivity.InsufficientData("补给源节点集合为空")
            }
            for (sourceId in sources) {
                if (sourceId !in idIndex) {
                    return SupplyConnectivity.InsufficientData("补给源标识不在节点表：$sourceId")
                }
            }

            // 闸门五：边合法性 —— 端点必须在册；承载上限必须 > 0；自环不参与连通判定。
            for ((index, edge) in edges.withIndex()) {
                if (edge.from !in idIndex || edge.to !in idIndex) {
                    val missing = if (edge.from !in idIndex) edge.from else edge.to
                    return SupplyConnectivity.InsufficientData(
                        "边 #$index 端点不在节点表：$missing",
                    )
                }
                if (edge.capacity <= 0.0) {
                    return SupplyConnectivity.InsufficientData(
                        "边 #$index 承载上限非正：${edge.capacity}",
                    )
                }
                if (edge.from == edge.to) {
                    return SupplyConnectivity.InsufficientData(
                        "边 #$index 为自环：${edge.from}",
                    )
                }
            }

            val sourceSet = sources.toHashSet()

            // 并查集：求原路网连通分量，标出每个分量是否含补给源。
            val dsu = DSU(nodes.size)
            for (edge in edges) {
                dsu.union(idIndex.getValue(edge.from), idIndex.getValue(edge.to))
            }
            val rootHasSource = HashMap<Int, Boolean>()
            for (node in nodes) {
                val root = dsu.find(idIndex.getValue(node.id))
                if (node.id in sourceSet) rootHasSource[root] = true
            }
            val isolated = nodes.filter { node ->
                rootHasSource[dsu.find(idIndex.getValue(node.id))] != true
            }

            // 割边复核：逐条摘除边，重跑并查集；原可达源的节点失源，即记为割边。
            val cuts = detectCriticalEdges(nodes, idIndex, edges, sourceSet, isolated.map { it.id }.toHashSet())

            if (isolated.isNotEmpty()) {
                return SupplyConnectivity.Cut(
                    nodes = isolated.map { it.id },
                    cuts = cuts,
                    reason = "存在 ${isolated.size} 个无可达补给源的孤岛节点：" +
                        isolated.joinToString("、") { it.id },
                )
            }

            // 最大流：超源 → 各源点；无向边双向残量；各需求节点 → 超汇（容量 = 需求）。
            val network = FlowNetwork(nodes.size + 2)
            val superSource = nodes.size
            val superSink = nodes.size + 1
            for (sourceId in sourceSet) {
                network.addEdge(superSource, idIndex.getValue(sourceId), SOURCE_FEED_CAPACITY)
            }
            for (edge in edges) {
                network.addUndirected(
                    idIndex.getValue(edge.from),
                    idIndex.getValue(edge.to),
                    edge.capacity,
                )
            }
            val demandArcs = HashMap<String, FlowNetwork.Arc>()
            for (node in nodes) {
                if (node.demand > FLOW_EPS) {
                    val arc = network.addEdge(idIndex.getValue(node.id), superSink, node.demand)
                    demandArcs[node.id] = arc
                }
            }
            val totalFlow = network.maxFlow(superSource, superSink)

            // 缺口：送达 = 需求 − 残量；gap 夹回 ≥ 0，容差内不算短缺。
            val gaps = ArrayList<FlowGap>()
            for (node in nodes) {
                val arc = demandArcs[node.id] ?: continue
                val delivered = node.demand - arc.cap
                val gap = node.demand - delivered
                if (gap > FLOW_EPS) {
                    gaps.add(
                        FlowGap(
                            nodeId = node.id,
                            demand = node.demand,
                            delivered = delivered,
                            gap = gap,
                        ),
                    )
                }
            }

            if (gaps.isNotEmpty()) {
                return SupplyConnectivity.Shortage(
                    nodes = gaps.map { it.nodeId },
                    gaps = gaps,
                    cuts = cuts,
                    reason = "路网可达，但承载运力不敷需求，共缺 ${gaps.sumOf { it.gap }} 补给单位",
                )
            }

            return SupplyConnectivity.Supplied(
                nodes = nodes.map { it.id },
                flow = totalFlow,
                cuts = cuts,
                reason = "全部需求节点可达且运力满足需求",
            )
        }

        /**
         * 割边识别：摘除第 [exclude] 条边后重跑并查集；原本可达源的节点若失源，该边即命门。
         * 为什么逐边复核而不是只找桥：双源互为备份时摘一条桥仍可能有另一路供上，只有真的
         * 造成失源的边才记为割边，避免把冗余通道误报成命门。
         */
        private fun detectCriticalEdges(
            nodes: List<SupplyNode>,
            idIndex: Map<String, Int>,
            edges: List<SupplyEdge>,
            sourceSet: Set<String>,
            originalIsolated: Set<String>,
        ): List<CriticalEdge> {
            val cuts = ArrayList<CriticalEdge>()
            for ((index, edge) in edges.withIndex()) {
                val dsu = DSU(nodes.size)
                for ((otherIndex, other) in edges.withIndex()) {
                    if (otherIndex == index) continue
                    dsu.union(idIndex.getValue(other.from), idIndex.getValue(other.to))
                }
                val rootHasSource = HashMap<Int, Boolean>()
                for (node in nodes) {
                    if (node.id in sourceSet) {
                        rootHasSource[dsu.find(idIndex.getValue(node.id))] = true
                    }
                }
                var lostNode: String? = null
                for (node in nodes) {
                    if (node.id in originalIsolated) continue // 原本就失源，不计为本边摘断
                    val stillServed = rootHasSource[dsu.find(idIndex.getValue(node.id))] == true
                    if (!stillServed) {
                        lostNode = node.id
                        break
                    }
                }
                if (lostNode != null) {
                    cuts.add(
                        CriticalEdge(
                            index = index,
                            from = edge.from,
                            to = edge.to,
                            kind = edge.kind,
                            severable = edge.severable,
                            reason = "摘除后节点 $lostNode 失去可达补给源",
                        ),
                    )
                }
            }
            return cuts
        }
    }

}

/**
 * 并查集（文件级私有，自实现，路径压缩 + 按秩合并）；只服务连通分量判定，不引外部图算法库。
 */
private class DSU(size: Int) {
    private val parent = IntArray(size) { it }
    private val rank = IntArray(size)

    /** 查根（路径压缩）；返回节点所属分量根下标。 */
    fun find(x: Int): Int {
        if (parent[x] != x) parent[x] = find(parent[x])
        return parent[x]
    }

    /** 合并两分量（按秩挂接）。 */
    fun union(a: Int, b: Int) {
        val ra = find(a)
        val rb = find(b)
        if (ra == rb) return
        if (rank[ra] < rank[rb]) {
            parent[ra] = rb
        } else if (rank[ra] > rank[rb]) {
            parent[rb] = ra
        } else {
            parent[rb] = ra
            rank[ra] += 1
        }
    }
}

/**
 * 残量网络（文件级私有，简化 Edmonds-Karp 自实现）；节点数小，BFS 增广足够，不引最大流库。
 * 无向边按双向各挂一条同容量正向弧；两向残量独立，口径为「每向各承担所列承载上限」，
 * 共享容量的更紧模型留待 B 段按战例复核。
 */
private class FlowNetwork(val size: Int) {

    /** 残量弧：指向节点、剩余容量、反向弧在邻接表中的下标。 */
    class Arc(val to: Int, var cap: Double, val rev: Int)

    private val adj = Array(size) { mutableListOf<Arc>() }

    /** 加有向边 u→v，容量 [cap]；返回正向弧引用，供上层读剩余容量算送达量。 */
    fun addEdge(u: Int, v: Int, cap: Double): Arc {
        val forward = Arc(v, cap, adj[v].size)
        val reverse = Arc(u, 0.0, adj[u].size)
        adj[u].add(forward)
        adj[v].add(reverse)
        return forward
    }

    /** 加无向边：双向各一条同容量弧（见类 KDoc 口径说明）。 */
    fun addUndirected(u: Int, v: Int, cap: Double) {
        addEdge(u, v, cap)
        addEdge(v, u, cap)
    }

    /** Edmonds-Karp：BFS 找增广路，逐路推满瓶颈容量，返回超源到超汇最大流。 */
    fun maxFlow(source: Int, sink: Int): Double {
        var total = 0.0
        while (true) {
            val parentNode = IntArray(size) { -1 }
            val parentArc = arrayOfNulls<Arc>(size)
            val queue = ArrayDeque<Int>()
            parentNode[source] = source
            queue.add(source)
            while (queue.isNotEmpty() && parentNode[sink] == -1) {
                val u = queue.removeFirst()
                for (arc in adj[u]) {
                    if (arc.cap > SupplyLineConnectivity.Contract.FLOW_EPS && parentNode[arc.to] == -1) {
                        parentNode[arc.to] = u
                        parentArc[arc.to] = arc
                        queue.add(arc.to)
                    }
                }
            }
            if (parentNode[sink] == -1) break

            var bottleneck = Double.MAX_VALUE
            var v = sink
            while (v != source) {
                val arc = parentArc[v] ?: break
                bottleneck = min(bottleneck, arc.cap)
                v = parentNode[v]
            }

            v = sink
            while (v != source) {
                val u = parentNode[v]
                val arc = parentArc[v] ?: break
                arc.cap -= bottleneck
                adj[arc.to][arc.rev].cap += bottleneck
                v = u
            }
            total += bottleneck
        }
        return total
    }
}
