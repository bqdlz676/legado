package io.legado.app.ui.association

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 关系图力导布局 · 纯单步迭代器与状态迁移 reducer（纯 JVM，不引平台 / Compose / Canvas 类型）。
 *
 * 为什么存在：[RelationLayoutStepper] 把斥力 + 弹簧 + 阻尼 + 边界约束收成无状态纯函数，
 * 同一输入两次调用逐点一致（同代重复 step 幂等：不读时钟、不用随机数、不持有可变累积态）；
 * [RelationLayoutReducer] 把 [RelationLayoutEvent] 迁到 [RelationLayoutState]，代数不符的
 * 迟到步骤显式丢弃，不覆盖新代坐标。
 *
 * 边界口径：空图 / 超量 / 重复 id / 悬空边 / 非有限坐标 / 退化边界 / 非法权重 →
 * [StepOutcome.Rejected] 带原因码；合法输入 → [StepOutcome.Stepped] 带新快照与收敛标记。
 * 迭代事后坐标一旦非有限，按失败出口返回，不把 NaN/Inf 传进快照。
 */

/**
 * 力参数与阈值集中配置；默认值回源 [LayoutLimits]，调参走 [copy]，函数体内不散落魔法数。
 *
 * @property damping 合力保留率（阻尼），∈ (0,1]。
 * @property maxStep 单步位移上限，防初始堆叠合力爆发散。
 * @property repulsion 两两斥力强度。
 * @property attraction 弹簧刚度。
 * @property restLength 弹簧自然长度基线。
 * @property convergenceEps 收敛位移阈值。
 * @property maxNodes 节点硬上限。
 */
data class LayoutConfig(
    val damping: Double = LayoutLimits.DAMPING,
    val maxStep: Double = LayoutLimits.DEFAULT_MAX_STEP,
    val repulsion: Double = LayoutLimits.DEFAULT_REPULSION,
    val attraction: Double = LayoutLimits.DEFAULT_ATTRACTION,
    val restLength: Double = LayoutLimits.DEFAULT_REST_LENGTH,
    val convergenceEps: Double = LayoutLimits.CONVERGENCE_EPS,
    val maxNodes: Int = LayoutLimits.MAX_NODES,
) {
    companion object {
        /** 默认配置实例；单测可 copy 后覆盖单项。 */
        val Default: LayoutConfig = LayoutConfig()
    }
}

/** 单步迭代出口（sealed）：合法步进与拒绝出口一一对应，禁 null、禁裸抛。 */
sealed interface StepOutcome {

    /** 合法步进出口：新坐标快照 + 收敛标记。 */
    data class Stepped(
        val snapshot: LayoutSnapshot,
        val converged: Boolean,
    ) : StepOutcome

    /** 拒绝出口：输入非法，未产出有效布局；[reason] 说明原因，[detail] 留痕。 */
    data class Rejected(
        val reason: LayoutRejectReason,
        val detail: String,
    ) : StepOutcome
}

/**
 * 力导布局纯单步迭代器：只算坐标，不绘制节点与连线，不持有跨调用可变状态。
 */
object RelationLayoutStepper {

    /**
     * 校验布局图与边界合法性；返回首个命中的拒绝原因，合法返回 null。纯函数，不修改入参。
     *
     * @param graph 待校验布局图。
     * @param bounds 画布边界矩形。
     * @param config 集中配置（节点上限取自 [LayoutConfig.maxNodes]）。
     */
    fun validate(
        graph: LayoutGraph,
        bounds: LayoutBounds,
        config: LayoutConfig = LayoutConfig.Default,
    ): LayoutRejectReason? {
        // ① 空图：没有可布的点，sealed 拒入，不返回空坐标清单兜底成空白态。
        if (graph.nodes.isEmpty()) return LayoutRejectReason.EMPTY_GRAPH
        // ② 超量拒绝：节点数超硬上限直接拒入，不进入 O(n²) 两两斥力，也不做环形降级兜底。
        if (graph.nodes.size > config.maxNodes) return LayoutRejectReason.OVER_LIMIT

        val seenIds = HashSet<String>()
        // ③ 节点权重非法：非有限或为负会沿弹簧/斥力链失真，入口即拒。
        for (node in graph.nodes) {
            if (!node.weight.isFinite() || node.weight < 0.0) {
                return LayoutRejectReason.INVALID_WEIGHT
            }
            // ④ 重复节点 id：身份消歧失败，回显 id 会错位，入口即拒。
            if (!seenIds.add(node.id)) return LayoutRejectReason.DUPLICATE_NODE
        }

        // ⑤ 边权重非法同节点口径；悬空边任一端不在身份集合内，拒入，不静默挂成孤立点。
        for (edge in graph.edges) {
            if (!edge.weight.isFinite() || edge.weight < 0.0) {
                return LayoutRejectReason.INVALID_WEIGHT
            }
            if (!seenIds.contains(edge.a) || !seenIds.contains(edge.b)) {
                return LayoutRejectReason.DANGLING_EDGE
            }
        }

        // ⑥ 边界退化：矩形必须有限且左下不大于右上；否则钳位无意义，按入参非法拒入。
        if (!bounds.isFinite() || bounds.minX > bounds.maxX || bounds.minY > bounds.maxY) {
            return LayoutRejectReason.INVALID_BOUNDS
        }
        return null
    }

    /**
     * 生成初始坐标快照：首步无既有坐标时，节点按确定性圆环在中心附近紧凑落位（中心 + 等角环），
     * 不用随机数，同输入两次落位逐点一致。环半径锚定弹簧自然长度量级（不随画布短边放大），
     * 避免初始间距过大、首步斥力位移落到收敛阈值以下而误判收敛。
     */
    fun seedSnapshot(graph: LayoutGraph, bounds: LayoutBounds): LayoutSnapshot {
        val n = graph.nodes.size
        val centerX = (bounds.minX + bounds.maxX) / 2.0
        val centerY = (bounds.minY + bounds.maxY) / 2.0
        val halfW = (bounds.maxX - bounds.minX) / 2.0
        val halfH = (bounds.maxY - bounds.minY) / 2.0
        val ringRadius = minOf(LayoutLimits.DEFAULT_REST_LENGTH * SEED_RING_RADIUS_RATIO, halfW, halfH)
        val points = graph.nodes.mapIndexed { index, node ->
            val angle = 2.0 * Math.PI * index / n.coerceAtLeast(1)
            val x = if (n == 1) centerX else centerX + ringRadius * cos(angle)
            val y = if (n == 1) centerY else centerY + ringRadius * sin(angle)
            LayoutPoint(node.id, x, y, clamped = false)
        }
        return LayoutSnapshot(step = 0, points = points, maxDisplacement = 0.0)
    }

    /**
     * 推进一步：斥力摊开 + 弹簧拉近 + 阻尼衰减 + 边界钳位，返回新坐标快照与收敛标记。
     *
     * @param graph 布局图（节点 + 边）。
     * @param bounds 画布边界矩形。
     * @param previous 上一帧快照；null 表示首步，先按确定性圆环落位。
     * @param config 集中力参数与阈值配置。
     * @return [StepOutcome.Stepped] 带新快照与收敛标记；非法输入走 [StepOutcome.Rejected]。
     */
    fun step(
        graph: LayoutGraph,
        bounds: LayoutBounds,
        previous: LayoutSnapshot?,
        config: LayoutConfig = LayoutConfig.Default,
    ): StepOutcome {
        validate(graph, bounds, config)?.let { reason ->
            return StepOutcome.Rejected(reason, rejectDetail(reason, graph.nodes.size))
        }
        // 既有快照坐标有限性校验：NaN/±Infinity 会沿合力链污染整轮迭代，入口即拒。
        previous?.points?.forEach { point ->
            if (!point.x.isFinite() || !point.y.isFinite()) {
                return StepOutcome.Rejected(
                    LayoutRejectReason.NON_FINITE_COORD,
                    "既有快照坐标含 NaN/Inf：节点 ${point.id}",
                )
            }
        }

        val n = graph.nodes.size
        val ids = graph.nodes.map { it.id }
        val xs = DoubleArray(n)
        val ys = DoubleArray(n)
        if (previous == null) {
            val seed = seedSnapshot(graph, bounds)
            seed.points.forEachIndexed { index, point ->
                xs[index] = point.x
                ys[index] = point.y
            }
        } else {
            val byId = previous.points.associateBy { it.id }
            ids.forEachIndexed { index, id ->
                val point = byId.getValue(id)
                xs[index] = point.x
                ys[index] = point.y
            }
        }

        val fx = DoubleArray(n)
        val fy = DoubleArray(n)
        accumulateRepulsion(xs, ys, fx, fy, config)
        accumulateAttraction(xs, ys, ids, graph.edges, fx, fy, config)

        val nextX = DoubleArray(n)
        val nextY = DoubleArray(n)
        val clamped = BooleanArray(n)
        var maxDisplacement = 0.0

        for (i in 0 until n) {
            // 合力乘阻尼：阻尼 < 1 保证振荡逐步衰减；本件无速度残留，位移即本步合力折算量。
            var vx = fx[i] * config.damping
            var vy = fy[i] * config.damping

            // 单步位移钳位：速度帽把一步位移压到 maxStep 以内，防初始堆叠把合力推到爆发散。
            val speed = hypot(vx, vy)
            if (speed > config.maxStep) {
                val scale = config.maxStep / speed
                vx *= scale
                vy *= scale
            }

            var nx = xs[i] + vx
            var ny = ys[i] + vy
            // 边界钳位：被挤到边缘的点一律收进矩形，钳过的留痕到 clamped[i]。
            if (nx < bounds.minX) { nx = bounds.minX; clamped[i] = true }
            if (nx > bounds.maxX) { nx = bounds.maxX; clamped[i] = true }
            if (ny < bounds.minY) { ny = bounds.minY; clamped[i] = true }
            if (ny > bounds.maxY) { ny = bounds.maxY; clamped[i] = true }

            // 事后非有限守卫：新坐标一旦 NaN/Inf，按失败出口返回，不把非有限值传进下一步快照。
            if (!nx.isFinite() || !ny.isFinite()) {
                return StepOutcome.Rejected(
                    LayoutRejectReason.NON_FINITE_RESULT,
                    "迭代事后坐标非有限：节点 ${ids[i]}",
                )
            }

            nextX[i] = nx
            nextY[i] = ny
            val displacement = hypot(nx - xs[i], ny - ys[i])
            if (displacement > maxDisplacement) maxDisplacement = displacement
        }

        val points = ids.mapIndexed { index, id ->
            LayoutPoint(id, nextX[index], nextY[index], clamped[index])
        }
        val snapshot = LayoutSnapshot(
            step = (previous?.step ?: 0) + 1,
            points = points,
            maxDisplacement = maxDisplacement,
        )
        val converged = maxDisplacement < config.convergenceEps
        return StepOutcome.Stepped(snapshot, converged)
    }

    /** 两两斥力：F_rep = repulsion / 距离，距离越近推开越强；重合点按下标派生确定性方向分离。 */
    private fun accumulateRepulsion(
        xs: DoubleArray,
        ys: DoubleArray,
        fx: DoubleArray,
        fy: DoubleArray,
        config: LayoutConfig,
    ) {
        val n = xs.size
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                var dx = xs[j] - xs[i]
                var dy = ys[j] - ys[i]
                var d = hypot(dx, dy)
                if (d < COINCIDENT_EPS) {
                    // 重合点零向量无法定方向；黄金角 + 序号偏移派生角度，不用随机数（保确定性）。
                    val angle = i * GOLDEN_ANGLE + j * INDEX_ANGLE_STEP
                    dx = cos(angle)
                    dy = sin(angle)
                    d = COINCIDENT_MIN_DIST
                }
                val ux = dx / d
                val uy = dy / d
                val repulsion = config.repulsion / d
                fx[i] -= repulsion * ux
                fy[i] -= repulsion * uy
                fx[j] += repulsion * ux
                fy[j] += repulsion * uy
            }
        }
    }

    /** 边引力（弹簧）：F_attr = attraction ×（当前距离 - 理想长度）；共现权重越高理想长度越短。 */
    private fun accumulateAttraction(
        xs: DoubleArray,
        ys: DoubleArray,
        ids: List<String>,
        edges: List<LayoutEdge>,
        fx: DoubleArray,
        fy: DoubleArray,
        config: LayoutConfig,
    ) {
        val indexById = ids.withIndex().associate { it.value to it.index }
        for (edge in edges) {
            val a = indexById[edge.a] ?: continue
            val b = indexById[edge.b] ?: continue
            val dx = xs[b] - xs[a]
            val dy = ys[b] - ys[a]
            val d = hypot(dx, dy)
            if (d < COINCIDENT_EPS) continue
            val ux = dx / d
            val uy = dy / d
            // 理想长度按边权重收缩：weight 高的强共现对弹簧更短（D14 R4 口径）。
            val ideal = config.restLength - minOf(edge.weight, WEIGHT_CAP) * WEIGHT_LENGTH_STEP
            val pull = config.attraction * (d - ideal)
            fx[a] += pull * ux
            fy[a] += pull * uy
            fx[b] -= pull * ux
            fy[b] -= pull * uy
        }
    }

    /** 重合判定阈值：距离小于此值按重合点处理，避免零向量除零。 */
    private const val COINCIDENT_EPS: Double = 1e-9

    /** 重合点分离基准距离：重合对先推到此距离以上，再交给正常斥力。 */
    private const val COINCIDENT_MIN_DIST: Double = 2.0

    /** 黄金角（弧度）：重合点派生方向用，相邻下标错开角度，避免同向堆叠。 */
    private const val GOLDEN_ANGLE: Double = 2.399963229728653

    /** 重合点方向的序号步长（弧度）：与黄金角叠加，保证 i/j 互换时方向仍不同。 */
    private const val INDEX_ANGLE_STEP: Double = 0.7

    /** 初始落环半径相对弹簧自然长度的比例：首步在中心附近成紧凑小簇，不随画布尺寸放大。 */
    private const val SEED_RING_RADIUS_RATIO: Double = 0.5

    /** 权重收缩封顶：边权重超过此值不再继续缩短理想长度。 */
    private const val WEIGHT_CAP: Double = 10.0

    /** 单位权重对应的理想长度收缩量（px 参考量级）。 */
    private const val WEIGHT_LENGTH_STEP: Double = 2.0

    /** 拒绝说明文案：按原因码带上限/节点数留痕，供 reducer 填入失败态。 */
    internal fun rejectDetail(reason: LayoutRejectReason, nodeCount: Int): String = when (reason) {
        LayoutRejectReason.EMPTY_GRAPH -> "节点列表为空，无点可布"
        LayoutRejectReason.OVER_LIMIT -> "节点 $nodeCount 超上限 ${LayoutLimits.MAX_NODES}"
        LayoutRejectReason.DUPLICATE_NODE -> "节点 id 重复，身份消歧失败"
        LayoutRejectReason.DANGLING_EDGE -> "边指向不存在的节点 id"
        LayoutRejectReason.NON_FINITE_COORD -> "既有快照坐标含 NaN/Inf"
        LayoutRejectReason.INVALID_BOUNDS -> "边界矩形退化或非有限"
        LayoutRejectReason.INVALID_WEIGHT -> "节点/边权重非有限或为负"
        LayoutRejectReason.NON_FINITE_RESULT -> "迭代事后坐标非有限"
    }
}

/**
 * 布局状态迁移纯函数：[RelationLayoutEvent] × [RelationLayoutState] → 新状态。
 * 同一 `(state, event)` 两次调用结论逐字段一致；不联网、不读时钟、不持有可变状态。
 */
object RelationLayoutReducer {

    /**
     * 迁移入口：返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前状态。
     * @param event 待处理事件。
     * @return 迁移后的状态；代数不符的迟到/重复步骤原样保留当前态。
     */
    fun reduce(state: RelationLayoutState, event: RelationLayoutEvent): RelationLayoutState =
        when (event) {
            is RelationLayoutEvent.BuildGraph -> onBuild(state, event)
            is RelationLayoutEvent.Step -> onStep(state, event)
            is RelationLayoutEvent.Reset -> RelationLayoutState.Uninitialized
        }

    /** 建图：先校验；超量落 [RelationLayoutState.RejectedOverLimit]，其余非法落 [RelationLayoutState.Failed]；合法则进迭代中态并抬代数。 */
    private fun onBuild(
        state: RelationLayoutState,
        event: RelationLayoutEvent.BuildGraph,
    ): RelationLayoutState {
        val graph = LayoutGraph(event.nodes, event.edges)
        val reject = RelationLayoutStepper.validate(graph, event.bounds)
        if (reject == LayoutRejectReason.OVER_LIMIT) {
            return RelationLayoutState.RejectedOverLimit(
                nodeCount = event.nodes.size,
                reason = reject,
                detail = "节点 ${event.nodes.size} 超上限 ${LayoutLimits.MAX_NODES}",
            )
        }
        if (reject != null) {
            return RelationLayoutState.Failed(
                failureCode = LayoutFailureCode.OTHER,
                rejectReason = reject,
                detail = RelationLayoutStepper.rejectDetail(reject, event.nodes.size),
            )
        }
        val seed = RelationLayoutStepper.seedSnapshot(graph, event.bounds)
        val generation = currentGeneration(state) + 1
        return RelationLayoutState.Iterating(
            generation = generation,
            graph = graph,
            bounds = event.bounds,
            snapshot = seed,
            steps = 0,
            maxDisplacement = 0.0,
        )
    }

    /** 推进一步：非迭代中态或代数不符 → 原样保留；合法步进按收敛 / 步数上限 / 继续迭代三出口迁移。 */
    private fun onStep(
        state: RelationLayoutState,
        event: RelationLayoutEvent.Step,
    ): RelationLayoutState {
        if (state !is RelationLayoutState.Iterating || state.generation != event.generation) {
            return state
        }
        val outcome = RelationLayoutStepper.step(state.graph, state.bounds, state.snapshot)
        return when (outcome) {
            is StepOutcome.Stepped -> {
                val steps = state.steps + 1
                when {
                    outcome.converged -> RelationLayoutState.Converged(
                        snapshot = outcome.snapshot,
                        steps = steps,
                        finalMaxDisplacement = outcome.snapshot.maxDisplacement,
                    )
                    steps >= LayoutLimits.MAX_STEPS -> RelationLayoutState.Failed(
                        failureCode = LayoutFailureCode.OTHER,
                        rejectReason = null,
                        detail = "步数上限 ${LayoutLimits.MAX_STEPS} 用尽仍未收敛",
                    )
                    else -> state.copy(
                        snapshot = outcome.snapshot,
                        steps = steps,
                        maxDisplacement = outcome.snapshot.maxDisplacement,
                    )
                }
            }
            is StepOutcome.Rejected -> RelationLayoutState.Failed(
                failureCode = if (outcome.reason == LayoutRejectReason.NON_FINITE_RESULT) {
                    LayoutFailureCode.NON_FINITE_RESULT
                } else {
                    LayoutFailureCode.OTHER
                },
                rejectReason = outcome.reason,
                detail = outcome.detail,
            )
        }
    }

    /** 取当前代数：迭代中态回带代数，其余态按 0 起算，建图时 +1。 */
    private fun currentGeneration(state: RelationLayoutState): Long =
        when (state) {
            is RelationLayoutState.Iterating -> state.generation
            else -> 0L
        }
}
