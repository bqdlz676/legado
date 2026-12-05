package io.legado.app.core.globe

import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 人物关系图 · 屏幕投影与聚合决策内核（纯 JVM 纯函数，零平台依赖）。
 *
 * 归属理由：力导向产物（世界坐标 + 关系边强度）到屏幕坐标的适配缩放、居中留边、
 * 缩放档位吸附、近距节点聚簇、标签避让与密度降级、边宽分段，全是只吃 Double 标量
 * 与二维坐标的纯几何/决策，不引用 Android / Compose / 画布类型，可被纯 JVM 复用、
 * 可直接单测；节点绘制、连线样式、手势拖拽一律不在本文件。
 *
 * 边界口径（对齐 core 纯净约定：禁 null、禁裸抛，异常输入进 sealed 结果）：
 *  - 空图 → [RelationGraphProjected.Empty]；
 *  - 视窗尺寸 0 / 簇阈值 ≤0 / 档位 ≤0 / 缩放上下限倒置 / 非有限坐标 / 边下标越界 /
 *    自环边 / 强度非有限 → [RelationGraphProjected.InsufficientData]，带原因；
 *  - 标签候选超过密度上限 → [RelationGraphProjected.Degraded]，只保留簇代表标签；
 *  - 正常投影 → [RelationGraphProjected.Projected]。
 *
 * 确定性：全程无随机数；簇代表按「加权度 → 原下标 → id 字典序」三级确定性排序，
 * 同输入两次跑出逐位相同的屏幕坐标与标签位。
 */
object RelationGraphProjection {

    /**
     * 跑一次投影决策。输入列表不可变，结果为纯数据快照。
     *
     * @param nodes 力导向后的节点（id + 世界二维坐标 + 展示名）
     * @param edges 关系边（a/b 为节点下标；strength ∈ [0,1]，越大关系越强）
     * @param viewportWidth 视窗宽（屏幕 px）；≤0 走 INVALID_VIEWPORT 分支
     * @param viewportHeight 视窗高（屏幕 px）；≤0 走 INVALID_VIEWPORT 分支
     * @param config 适配 / 档位 / 聚簇 / 标签 / 边宽阈值集中配置
     */
    fun project(
        nodes: List<RelationGraphNode>,
        edges: List<RelationGraphEdge>,
        viewportWidth: Double,
        viewportHeight: Double,
        config: RelationProjectionConfig = RelationProjectionConfig.Default,
    ): RelationGraphProjected {
        // ① 空图：无节点可投影，显式 Empty，不产出空坐标列表兜底。
        if (nodes.isEmpty()) {
            return RelationGraphProjected.Empty
        }

        // ② 视窗合法性：宽或高 ≤0 时除零与居中都无意义，入口即拒。
        if (viewportWidth <= 0.0 || viewportHeight <= 0.0) {
            return RelationGraphProjected.InsufficientData(InsufficientDataReason.INVALID_VIEWPORT)
        }

        // ③ 配置合法性：簇阈值 ≤0 会把全体节点并成一簇；档位 ≤0 吸附无定义；
        //    上下限倒置夹取无方向。三类非法配置显式分支，不静默改默认值。
        if (config.clusterThresholdPx <= 0.0) {
            return RelationGraphProjected.InsufficientData(InsufficientDataReason.INVALID_CLUSTER_THRESHOLD)
        }
        if (config.zoomStep <= 0.0 || config.minZoom > config.maxZoom) {
            return RelationGraphProjected.InsufficientData(InsufficientDataReason.INVALID_CONFIG)
        }

        // ④ 非有限坐标：NaN / ±Infinity 会沿包围盒、居中、缩放链污染整条投影，
        //    入口即拒，不进几何计算。
        if (nodes.any { !it.x.isFinite() || !it.y.isFinite() || it.id.isEmpty() }) {
            return RelationGraphProjected.InsufficientData(InsufficientDataReason.NON_FINITE_INPUT)
        }

        // ⑤ 边合法性：下标越界 / 自环 / 强度非有限，显式分支，不静默跳过非法边。
        for (edge in edges) {
            if (edge.a < 0 || edge.b < 0 || edge.a >= nodes.size || edge.b >= nodes.size) {
                return RelationGraphProjected.InsufficientData(InsufficientDataReason.EDGE_INDEX_OUT_OF_RANGE)
            }
            if (edge.a == edge.b) {
                return RelationGraphProjected.InsufficientData(InsufficientDataReason.SELF_LOOP_EDGE)
            }
            if (!edge.strength.isFinite()) {
                return RelationGraphProjected.InsufficientData(InsufficientDataReason.NON_FINITE_INPUT)
            }
        }

        // ⑥ 视窗适配：世界包围盒等比缩放（取宽高方向较小系数，保证不溢出）+ 居中 + 留边。
        val minX = nodes.minOf { it.x }
        val maxX = nodes.maxOf { it.x }
        val minY = nodes.minOf { it.y }
        val maxY = nodes.maxOf { it.y }
        val worldW = maxX - minX
        val worldH = maxY - minY
        val availW = viewportWidth - 2.0 * config.margin
        val availH = viewportHeight - 2.0 * config.margin
        // 零范围（单点或全体共线/重合）：fitScale 无定义，退化为 1.0，仅做居中。
        val fitScale = when {
            worldW <= config.worldEps || worldH <= config.worldEps -> 1.0
            else -> minOf(availW / worldW, availH / worldH)
        }

        // ⑦ 缩放档位吸附：连续缩放先夹到上下限，再按档位取整，避免浮点漂移让节点
        //    每帧微抖；吸附后再夹一次，防档位边界把结果顶出上下限。
        val snappedZoom = snapZoom(config.zoom, config)
        val scale = fitScale * snappedZoom
        val worldCenterX = (minX + maxX) / 2.0
        val worldCenterY = (minY + maxY) / 2.0
        val screenCenterX = viewportWidth / 2.0
        val screenCenterY = viewportHeight / 2.0

        // 世界 y 向上、屏幕 y 向下，投影时 y 取反（对齐 GlobeProjection 坐标约定）。
        val screenXs = nodes.map { screenCenterX + (it.x - worldCenterX) * scale }
        val screenYs = nodes.map { screenCenterY - (it.y - worldCenterY) * scale }

        // ⑧ 加权度：簇代表选取与边宽分段共用，先按边强度累计一次。
        val degreeWeight = DoubleArray(nodes.size)
        for (edge in edges) {
            val w = edge.strength.coerceIn(0.0, 1.0)
            degreeWeight[edge.a] += w
            degreeWeight[edge.b] += w
        }

        // ⑨ 近距聚簇：屏幕距离 ≤ 阈值的节点并入同一簇；簇心取成员屏幕坐标均值。
        val clusters = cluster(nodes.indices.toList(), screenXs, screenYs, config, degreeWeight)
        val clusterOf = IntArray(nodes.size) { -1 }
        clusters.forEach { cluster ->
            cluster.memberIndices.forEach { idx -> clusterOf[idx] = cluster.id }
        }

        val baseNodes = nodes.mapIndexed { i, node ->
            val cid = clusterOf[i]
            val size = if (cid >= 0) clusters[cid].size else 1
            ProjectedScreenNode(
                id = node.id,
                text = node.label,
                worldX = node.x,
                worldY = node.y,
                x = screenXs[i],
                y = screenYs[i],
                clusterId = cid,
                clusterSize = size,
                label = null,
            )
        }

        // ⑩ 标签避让：候选位优先右上，冲突依次换左上 / 右下 / 左下；超密降级只标簇代表。
        val labeled = placeLabels(baseNodes, clusters, config)
        val edgesOut = edges.map { edge ->
            val normalized = edge.strength.coerceIn(0.0, 1.0)
            ProjectedScreenEdge(
                a = edge.a,
                b = edge.b,
                strength = normalized,
                width = bucketEdgeWidth(normalized, config),
            )
        }

        val graph = ProjectedGraph(
            nodes = labeled.nodes,
            edges = edgesOut,
            clusters = clusters,
            effectiveZoom = snappedZoom,
        )

        return if (labeled.overDense) {
            RelationGraphProjected.Degraded(graph, ProjectionDegradationReason.TOO_DENSE_LABELS)
        } else {
            RelationGraphProjected.Projected(
                nodes = graph.nodes,
                edges = graph.edges,
                clusters = graph.clusters,
                effectiveZoom = graph.effectiveZoom,
            )
        }
    }

    // ─────────────────────────── 缩放档位 ───────────────────────────

    /**
     * 连续缩放 → 档位取整：先夹到 [minZoom, maxZoom]，再按 zoomStep 吸附到最近档位；
     * 非有限请求退回 minZoom（离线兜底场景不把 NaN 传进缩放链）。
     */
    private fun snapZoom(requested: Double, config: RelationProjectionConfig): Double {
        if (!requested.isFinite()) return config.minZoom
        val clamped = requested.coerceIn(config.minZoom, config.maxZoom)
        val stepCount = ((clamped - config.minZoom) / config.zoomStep).roundToInt()
        return (config.minZoom + stepCount * config.zoomStep)
            .coerceIn(config.minZoom, config.maxZoom)
    }

    // ─────────────────────────── 聚簇 ───────────────────────────

    /**
     * 贪心单链聚簇：未入簇节点作为新簇种子，后续节点与种子屏幕距离 ≤ 阈值即并入；
     * 代表按「加权度降序 → 原下标升序 → id 字典序」三级确定性选取。
     */
    private fun cluster(
        indices: List<Int>,
        xs: List<Double>,
        ys: List<Double>,
        config: RelationProjectionConfig,
        degreeWeight: DoubleArray,
    ): List<ScreenCluster> {
        val clusterOf = IntArray(indices.size) { -1 }
        val raw = mutableListOf<MutableList<Int>>()
        for (i in indices.indices) {
            if (clusterOf[i] >= 0) continue
            val members = mutableListOf(i)
            clusterOf[i] = raw.size
            for (j in i + 1 until indices.size) {
                if (clusterOf[j] >= 0) continue
                val d = hypot(xs[i] - xs[j], ys[i] - ys[j])
                if (d <= config.clusterThresholdPx) {
                    clusterOf[j] = raw.size
                    members.add(j)
                }
            }
            raw.add(members)
        }
        return raw.mapIndexed { cid, members ->
            val representative = members.sortedWith(
                compareByDescending<Int> { degreeWeight[it] }
                    .thenBy { it }
                    .thenBy { indices[it] },
            ).first()
            val cx = members.map { xs[it] }.average()
            val cy = members.map { ys[it] }.average()
            ScreenCluster(
                id = cid,
                representativeIndex = representative,
                memberIndices = members,
                x = cx,
                y = cy,
                size = members.size,
            )
        }
    }

    // ─────────────────────────── 标签避让 ───────────────────────────

    /**
     * 标签位决策。返回标注后的节点列表 + 是否超密降级。
     *
     * 候选位优先级：右上 → 左上 → 右下 → 左下；与已落位标签矩形相交即换下一位，
     * 四位全冲突则隐藏该标签。超密（候选数 > maxLabeledNodes）时只给真实簇代表
     * 留标签，其余节点标签隐藏，走 Degraded 分支。
     */
    private fun placeLabels(
        nodes: List<ProjectedScreenNode>,
        clusters: List<ScreenCluster>,
        config: RelationProjectionConfig,
    ): LabelPlacementResult {
        val representativeIds = clusters.filter { it.size > 1 }.map { it.representativeId(nodes) }.toSet()
        // 可标注候选：簇代表 + 独立节点（独立节点自成一簇，天然是自己的代表）。
        val eligible = nodes.indices.filter { nodes[it].clusterId < 0 || nodes[it].id in representativeIds }
        val overDense = eligible.size > config.maxLabeledNodes

        val placedRects = mutableListOf<LabelRect>()
        val labeled = nodes.map { node ->
            // 超密降级只保留真实聚簇（size>1）的代表标签；独立节点在超密帧一并隐藏。
            val isClusterRepresentative = node.id in representativeIds
            val slot = when {
                overDense && !isClusterRepresentative -> null
                else -> resolveSlot(node, placedRects, config)
            }
            val label = slot?.let {
                val (ax, ay) = labelAnchor(node.x, node.y, it, config)
                placedRects.add(LabelRect(ax, ay, config))
                ScreenLabel(anchorX = ax, anchorY = ay, slot = it, hidden = false)
            } ?: ScreenLabel.hidden()
            node.copy(label = label)
        }
        return LabelPlacementResult(labeled, overDense)
    }

    /** 按优先级依次试四个候选位，返回首个不与已落位矩形相交的位；全冲突返回 null。 */
    private fun resolveSlot(
        node: ProjectedScreenNode,
        placedRects: List<LabelRect>,
        config: RelationProjectionConfig,
    ): LabelSlot? {
        for (slot in LabelSlot.entries) {
            val (ax, ay) = labelAnchor(node.x, node.y, slot, config)
            val rect = LabelRect(ax, ay, config)
            if (placedRects.none { it.overlaps(rect) }) return slot
        }
        return null
    }

    /** 标签锚点（矩形左上角）：相对节点坐标按候选象限偏移；右上为默认优先位。 */
    private fun labelAnchor(
        nodeX: Double,
        nodeY: Double,
        slot: LabelSlot,
        config: RelationProjectionConfig,
    ): Pair<Double, Double> = when (slot) {
        LabelSlot.TOP_RIGHT -> nodeX + config.labelPad to nodeY - config.labelPad - config.labelHeight
        LabelSlot.TOP_LEFT -> nodeX - config.labelPad - config.labelWidth to nodeY - config.labelPad - config.labelHeight
        LabelSlot.BOTTOM_RIGHT -> nodeX + config.labelPad to nodeY + config.labelPad
        LabelSlot.BOTTOM_LEFT -> nodeX - config.labelPad - config.labelWidth to nodeY + config.labelPad
    }

    // ─────────────────────────── 边宽分段 ───────────────────────────

    /**
     * 边宽按强度三段：≥ strongThreshold 强边 / ≥ mediumThreshold 中边 / 其余弱边；
     * 阈值钉在配置里，函数体内不散落魔法数。
     */
    private fun bucketEdgeWidth(strength: Double, config: RelationProjectionConfig): Double = when {
        strength >= config.strongThreshold -> config.widthStrong
        strength >= config.mediumThreshold -> config.widthMedium
        else -> config.widthWeak
    }

    private data class LabelPlacementResult(
        val nodes: List<ProjectedScreenNode>,
        val overDense: Boolean,
    )

    /** 已落位标签矩形（纯几何相交判定，不持有平台测量结果）。 */
    private data class LabelRect(val x0: Double, val y0: Double, val x1: Double, val y1: Double) {
        constructor(ax: Double, ay: Double, config: RelationProjectionConfig) :
            this(ax, ay, ax + config.labelWidth, ay + config.labelHeight)

        fun overlaps(other: LabelRect): Boolean =
            x0 < other.x1 && x1 > other.x0 && y0 < other.y1 && y1 > other.y0
    }
}

// ─────────────────────────── 输入数据 ───────────────────────────

/** 节点输入（不可变；id 仅作回显，投影计算走下标）。 */
data class RelationGraphNode(
    val id: String,
    /** 展示名；纯文本，颜色 / 字号由视觉层另定。 */
    val label: String,
    val x: Double,
    val y: Double,
)

/** 关系边输入；a / b 为节点在 nodes 列表中的下标；strength ∈ [0,1]。 */
data class RelationGraphEdge(
    val a: Int,
    val b: Int,
    val strength: Double,
)

// ─────────────────────────── 输出数据 ───────────────────────────

/** 投影后的单节点（屏幕坐标 + 所属簇 + 标签位）。 */
data class ProjectedScreenNode(
    val id: String,
    /** 节点展示名原文（与落位标签 [label] 区分：一为文本，一为屏幕标签位）。 */
    val text: String,
    val worldX: Double,
    val worldY: Double,
    /** 屏幕 x（px，视窗左上角为原点）。 */
    val x: Double,
    /** 屏幕 y（px，向下为正）。 */
    val y: Double,
    /** 所属簇下标；-1 表示独立节点。 */
    val clusterId: Int,
    /** 簇内成员数；独立节点恒为 1。 */
    val clusterSize: Int,
    val label: ScreenLabel?,
)

/** 投影后的关系边；width 为分段后的屏幕线宽。 */
data class ProjectedScreenEdge(
    val a: Int,
    val b: Int,
    val strength: Double,
    val width: Double,
)

/** 屏幕聚簇：成员下标 + 代表下标 + 簇心屏幕坐标 + 成员数。 */
data class ScreenCluster(
    val id: Int,
    val representativeIndex: Int,
    val memberIndices: List<Int>,
    val x: Double,
    val y: Double,
    val size: Int,
) {
    /** 取代表节点 id；在节点列表上反查，供标签决策与上层回显使用。 */
    fun representativeId(nodes: List<ProjectedScreenNode>): String =
        nodes[representativeIndex].id
}

/** 标签位；hidden=true 表示超密或全冲突降级，本帧不绘制该标签。 */
data class ScreenLabel(
    val anchorX: Double,
    val anchorY: Double,
    val slot: LabelSlot?,
    val hidden: Boolean,
) {
    companion object {
        /** 隐藏标签工厂：无锚点、无候选位，视觉层跳过绘制。 */
        fun hidden(): ScreenLabel = ScreenLabel(0.0, 0.0, null, hidden = true)
    }
}

/** 标签候选象限；优先级即枚举声明顺序（右上 → 左上 → 右下 → 左下）。 */
enum class LabelSlot {
    TOP_RIGHT,
    TOP_LEFT,
    BOTTOM_RIGHT,
    BOTTOM_LEFT,
}

/** 投影成功后的纯数据束；Degraded 分支以它承载未完整标注的部分产物。 */
data class ProjectedGraph(
    val nodes: List<ProjectedScreenNode>,
    val edges: List<ProjectedScreenEdge>,
    val clusters: List<ScreenCluster>,
    val effectiveZoom: Double,
)

/**
 * 投影结果（sealed）：四种出口一一对应一条边界分支，禁 null、禁裸抛。
 */
sealed class RelationGraphProjected {

    /** 正常投影：屏幕节点 / 分段边 / 聚簇 / 实际生效档位。 */
    data class Projected(
        val nodes: List<ProjectedScreenNode>,
        val edges: List<ProjectedScreenEdge>,
        val clusters: List<ScreenCluster>,
        val effectiveZoom: Double,
    ) : RelationGraphProjected()

    /** 降级分支：部分产物仍可用（只标簇代表），reason 说明降级原因。 */
    data class Degraded(
        val partial: ProjectedGraph,
        val reason: ProjectionDegradationReason,
    ) : RelationGraphProjected()

    /** 空图：无节点可投影。 */
    object Empty : RelationGraphProjected()

    /** 数据 / 配置不足：未产出有效投影，reason 说明拒入原因。 */
    data class InsufficientData(val reason: InsufficientDataReason) : RelationGraphProjected()
}

/** 降级原因枚举（纯 JVM，无平台类型）。 */
enum class ProjectionDegradationReason {
    /** 标签候选超过密度上限，只保留簇代表标签，其余隐藏。 */
    TOO_DENSE_LABELS,
}

/** 拒入原因枚举（纯 JVM，无平台类型）。 */
enum class InsufficientDataReason {
    /** 节点坐标或边强度含 NaN / ±Infinity，或节点 id 为空。 */
    NON_FINITE_INPUT,

    /** 视窗宽或高 ≤0。 */
    INVALID_VIEWPORT,

    /** 簇阈值 ≤0，会把全体节点并成一簇。 */
    INVALID_CLUSTER_THRESHOLD,

    /** 档位 ≤0 或缩放上下限倒置等配置非法。 */
    INVALID_CONFIG,

    /** 边下标越界（负或 ≥ 节点数）。 */
    EDGE_INDEX_OUT_OF_RANGE,

    /** 边两端指向同一节点（自环）。 */
    SELF_LOOP_EDGE,
}

/**
 * 适配 / 档位 / 聚簇 / 标签 / 边宽阈值集中配置。
 * 阈值与系数全部钉在这一处，函数体内不散落魔法数；改调参只动本类。
 */
data class RelationProjectionConfig(
    /** 视窗留边（px）：投影结果不得越过这条内边界。 */
    val margin: Double = DEFAULT_MARGIN,
    /** 请求的连续缩放档位；投影时吸附到最近 zoomStep。 */
    val zoom: Double = DEFAULT_ZOOM,
    /** 缩放档位步长；≤0 走 INVALID_CONFIG 分支。 */
    val zoomStep: Double = DEFAULT_ZOOM_STEP,
    /** 缩放下限；请求值低于此值夹到此值。 */
    val minZoom: Double = DEFAULT_MIN_ZOOM,
    /** 缩放上限；请求值高于此值夹到此值。 */
    val maxZoom: Double = DEFAULT_MAX_ZOOM,
    /** 聚簇屏幕距离阈值（px）；≤0 走 INVALID_CLUSTER_THRESHOLD 分支。 */
    val clusterThresholdPx: Double = DEFAULT_CLUSTER_THRESHOLD_PX,
    /** 标签估算宽（px）；纯几何避让用，实际文字测量由视觉层负责。 */
    val labelWidth: Double = DEFAULT_LABEL_WIDTH,
    /** 标签估算高（px）。 */
    val labelHeight: Double = DEFAULT_LABEL_HEIGHT,
    /** 标签与节点圆心的留白（px）。 */
    val labelPad: Double = DEFAULT_LABEL_PAD,
    /** 一帧允许落位标签的上限；超过即超密降级只标簇代表。 */
    val maxLabeledNodes: Int = DEFAULT_MAX_LABELED_NODES,
    /** 强边强度阈值：≥ 此值走强边宽。 */
    val strongThreshold: Double = DEFAULT_STRONG_THRESHOLD,
    /** 中边强度阈值：≥ 此值且 < 强阈值走中边宽。 */
    val mediumThreshold: Double = DEFAULT_MEDIUM_THRESHOLD,
    /** 强边线宽（px）。 */
    val widthStrong: Double = DEFAULT_WIDTH_STRONG,
    /** 中线宽（px）。 */
    val widthMedium: Double = DEFAULT_WIDTH_MEDIUM,
    /** 弱边线宽（px）。 */
    val widthWeak: Double = DEFAULT_WIDTH_WEAK,
    /** 世界包围盒零范围判定阈值：宽或高低于此值视为单点/共线退化。 */
    val worldEps: Double = DEFAULT_WORLD_EPS,
) {
    companion object {
        /** 默认配置实例；单测可调参拷贝（copy）后传入。 */
        val Default: RelationProjectionConfig = RelationProjectionConfig()

        const val DEFAULT_MARGIN: Double = 24.0
        const val DEFAULT_ZOOM: Double = 1.0
        const val DEFAULT_ZOOM_STEP: Double = 0.25
        const val DEFAULT_MIN_ZOOM: Double = 0.25
        const val DEFAULT_MAX_ZOOM: Double = 4.0
        const val DEFAULT_CLUSTER_THRESHOLD_PX: Double = 18.0
        const val DEFAULT_LABEL_WIDTH: Double = 56.0
        const val DEFAULT_LABEL_HEIGHT: Double = 18.0
        const val DEFAULT_LABEL_PAD: Double = 6.0
        const val DEFAULT_MAX_LABELED_NODES: Int = 24
        const val DEFAULT_STRONG_THRESHOLD: Double = 0.66
        const val DEFAULT_MEDIUM_THRESHOLD: Double = 0.33
        const val DEFAULT_WIDTH_STRONG: Double = 3.0
        const val DEFAULT_WIDTH_MEDIUM: Double = 2.0
        const val DEFAULT_WIDTH_WEAK: Double = 1.0
        const val DEFAULT_WORLD_EPS: Double = 1e-9
    }
}
