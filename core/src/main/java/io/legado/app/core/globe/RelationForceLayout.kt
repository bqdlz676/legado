package io.legado.app.core.globe

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 人物关系力导向布局内核（纯 JVM 纯函数迭代器，零平台依赖）。
 *
 * 归属理由：关系图节点斥力 / 边引力 / 阻尼衰减 / 稳定判据 / 超步上限，全是只吃
 * Double 标量与二维坐标的纯数学，不引用 Android / Compose / 画布类型，可被纯 JVM
 * 复用、可直接单测；节点绘制、连线样式、交互拖拽一律不在本文件。
 *
 * 边界口径（对齐 core 纯净约定：禁 null、禁裸抛，异常输入进 sealed 结果）：
 *  - 空图 / 单点 / 非有限坐标 / 越界边下标 / 自环边 → [RelationLayoutResult.Rejected]，带原因；
 *  - 节点数超过 [RelationForceConfig.hugeNodeThreshold] → [RelationLayoutResult.Degraded]
 *    环形降级，避开 O(n²) 两两斥力；
 *  - 正常迭代：位移收敛到稳定判据以内 → [RelationLayoutResult.Converged]；撞超步上限 →
 *    [RelationLayoutResult.StepLimit]。
 *
 * 确定性：全程无随机数；重合点推开方向由节点下标派生，同输入两次跑出逐位相同的坐标。
 */
object RelationForceLayout {

    /**
     * 跑一次力导向迭代。输入列表不可变，结果为纯数据快照序列（每步一帧）。
     *
     * @param nodes 节点（id + 初始二维坐标）
     * @param edges 关系边（两端为节点下标；下标语义避免 id 同名消歧进内核）
     * @param config 力参数与阈值集中配置；默认值见 [RelationForceConfig]
     */
    fun layout(
        nodes: List<RelationNodeInput>,
        edges: List<RelationEdgeInput>,
        config: RelationForceConfig = RelationForceConfig.Default,
    ): RelationLayoutResult {
        // ① 空图：无节点可布，sealed 返回，不产出空坐标列表兜底。
        if (nodes.isEmpty()) {
            return RelationLayoutResult.Rejected(emptyList(), RejectionReason.EMPTY_GRAPH)
        }

        // ② 单点：无对偶力可算，原样回写坐标（孤立自洽，不施加任何位移）。
        if (nodes.size == 1) {
            val point = RelationPoint(nodes[0].id, nodes[0].x, nodes[0].y)
            return RelationLayoutResult.Rejected(
                listOf(RelationFrame(0, listOf(point), 0.0)),
                RejectionReason.SINGLE_NODE,
            )
        }

        // ③ 非有限坐标：NaN / ±Infinity 会沿合力链污染整条迭代，入口即拒，不进迭代。
        if (nodes.any { !it.x.isFinite() || !it.y.isFinite() }) {
            return RelationLayoutResult.Rejected(emptyList(), RejectionReason.NON_FINITE_INPUT)
        }

        // ④ 边合法性：关系边必须挂两个不同节点；非法边不静默丢弃、不静默跳过。
        for (edge in edges) {
            if (edge.a < 0 || edge.b < 0 || edge.a >= nodes.size || edge.b >= nodes.size) {
                return RelationLayoutResult.Rejected(
                    emptyList(),
                    RejectionReason.EDGE_INDEX_OUT_OF_RANGE,
                )
            }
            if (edge.a == edge.b) {
                return RelationLayoutResult.Rejected(emptyList(), RejectionReason.SELF_LOOP_EDGE)
            }
        }

        // ⑤ 超大图降级：两两斥力 O(n²) 在大节点数下既超时又力累积发散；
        //    环形排布是确定性、有界的兜底拓扑，不进入力迭代（迂回方案：不砍节点、不缩粒子）。
        if (nodes.size > config.hugeNodeThreshold) {
            val ring = ringLayout(nodes, config)
            return RelationLayoutResult.Degraded(
                listOf(RelationFrame(0, ring, 0.0)),
                DegradationReason.TOO_MANY_NODES,
                nodes.size,
            )
        }

        return iterate(nodes, edges, config)
    }

    // ─────────────────────────── 力迭代主循环 ───────────────────────────

    private fun iterate(
        nodes: List<RelationNodeInput>,
        edges: List<RelationEdgeInput>,
        config: RelationForceConfig,
    ): RelationLayoutResult {
        val n = nodes.size
        val xs = DoubleArray(n) { nodes[it].x }
        val ys = DoubleArray(n) { nodes[it].y }
        val vx = DoubleArray(n)
        val vy = DoubleArray(n)
        val ids = nodes.map { it.id }

        val frames = ArrayList<RelationFrame>()
        // 初始帧：step 0 记录原始坐标，本步位移为 0。
        frames.add(buildFrame(0, ids, xs, ys, 0.0))

        var converged: RelationLayoutResult.Converged? = null

        for (step in 1..config.maxSteps) {
            val fx = DoubleArray(n)
            val fy = DoubleArray(n)
            accumulateRepulsion(xs, ys, fx, fy, config)
            accumulateAttraction(xs, ys, edges, fx, fy, config)

            var maxDisplacement = 0.0
            for (i in 0 until n) {
                // 阻尼：速度 =（旧速度 + 本步合力）× 保留率；保留率 < 1 保证振荡逐步衰减。
                var nvx = (vx[i] + fx[i]) * config.damping
                var nvy = (vy[i] + fy[i]) * config.damping

                // 速度帽：单步位移不得超过 maxVelocity，防初始堆叠把合力推到爆发散。
                val speed = hypot(nvx, nvy)
                if (speed > config.maxVelocity) {
                    val scale = config.maxVelocity / speed
                    nvx *= scale
                    nvy *= scale
                }

                val nx = xs[i] + nvx
                val ny = ys[i] + nvy
                // NaN 兜底：新坐标一旦非有限，退回上一有限位置并清零速度，不把 NaN 传进下一步。
                if (!nx.isFinite() || !ny.isFinite()) {
                    vx[i] = 0.0
                    vy[i] = 0.0
                    continue
                }

                val displacement = hypot(nvx, nvy)
                if (displacement > maxDisplacement) maxDisplacement = displacement
                xs[i] = nx
                ys[i] = ny
                vx[i] = nvx
                vy[i] = nvy
            }

            frames.add(buildFrame(step, ids, xs, ys, maxDisplacement))

            // 稳定判据：本步全体节点最大位移低于阈值即视为布局稳定，提前收步。
            if (maxDisplacement < config.stabilityEps) {
                converged = RelationLayoutResult.Converged(frames, step, maxDisplacement)
                break
            }
        }

        return converged ?: run {
            val last = frames.last()
            RelationLayoutResult.StepLimit(frames, last.step, last.maxDisplacement)
        }
    }

    /** 两两斥力：距离越近推开越强；重合点按下标派生确定性方向分离。 */
    private fun accumulateRepulsion(
        xs: DoubleArray,
        ys: DoubleArray,
        fx: DoubleArray,
        fy: DoubleArray,
        config: RelationForceConfig,
    ) {
        val n = xs.size
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                var dx = xs[j] - xs[i]
                var dy = ys[j] - ys[i]
                var d = hypot(dx, dy)
                if (d < config.coincidenceEps) {
                    // 重合点：零向量无法定方向；黄金角 + 序号偏移派生角度，不用随机数（保确定性）。
                    val angle = i * GOLDEN_ANGLE + j * INDEX_ANGLE_STEP
                    dx = cos(angle)
                    dy = sin(angle)
                    d = config.minSeparation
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

    /** 边引力（胡克弹簧）：偏离理想长度 restLength 越多，拉 / 推力越大；重合边零向量不加力。 */
    private fun accumulateAttraction(
        xs: DoubleArray,
        ys: DoubleArray,
        edges: List<RelationEdgeInput>,
        fx: DoubleArray,
        fy: DoubleArray,
        config: RelationForceConfig,
    ) {
        for (edge in edges) {
            val a = edge.a
            val b = edge.b
            val dx = xs[b] - xs[a]
            val dy = ys[b] - ys[a]
            val d = hypot(dx, dy)
            if (d < config.coincidenceEps) continue
            val ux = dx / d
            val uy = dy / d
            val pull = config.attraction * (d - config.restLength)
            fx[a] += pull * ux
            fy[a] += pull * uy
            fx[b] -= pull * ux
            fy[b] -= pull * uy
        }
    }

    /** 超大图降级拓扑：等角环形排布，半径随节点数增长，保证一圈不叠点。 */
    private fun ringLayout(
        nodes: List<RelationNodeInput>,
        config: RelationForceConfig,
    ): List<RelationPoint> {
        val n = nodes.size
        val radius = config.restLength * sqrt(n.toDouble()) / 2.0
        return nodes.mapIndexed { i, node ->
            val angle = 2.0 * PI * i / n
            RelationPoint(node.id, radius * cos(angle), radius * sin(angle))
        }
    }

    private fun buildFrame(
        step: Int,
        ids: List<String>,
        xs: DoubleArray,
        ys: DoubleArray,
        maxDisplacement: Double,
    ): RelationFrame {
        val points = ids.mapIndexed { i, id -> RelationPoint(id, xs[i], ys[i]) }
        return RelationFrame(step, points, maxDisplacement)
    }

    /** 黄金角（弧度）：重合点派生方向用，相邻下标错开角度，避免同向堆叠。 */
    private const val GOLDEN_ANGLE: Double = 2.399963229728653

    /** 重合点方向的序号步长（弧度）：与黄金角叠加，保证 i/j 互换时方向仍不同。 */
    private const val INDEX_ANGLE_STEP: Double = 0.7
}

/** 节点输入（不可变；id 仅作回显，布局计算走下标）。 */
data class RelationNodeInput(
    val id: String,
    val x: Double,
    val y: Double,
)

/** 关系边输入；a / b 为节点在 nodes 列表中的下标。 */
data class RelationEdgeInput(
    val a: Int,
    val b: Int,
)

/** 布局后的单个节点坐标（纯数据，回显 id 供上层按身份回填）。 */
data class RelationPoint(
    val id: String,
    val x: Double,
    val y: Double,
)

/** 一帧迭代快照：第 step 步全体坐标 + 本步最大节点位移（稳定判据的依据）。 */
data class RelationFrame(
    val step: Int,
    val points: List<RelationPoint>,
    val maxDisplacement: Double,
)

/**
 * 力参数与阈值集中配置。阈值 / 系数全部钉在这一处，函数体内不散落魔法数；
 * 改调参只动本类，不碰迭代逻辑。
 */
data class RelationForceConfig(
    /** 斥力强度：两两斥力 ≈ repulsion / 距离；越大节点越互斥、摊得越开。 */
    val repulsion: Double = DEFAULT_REPULSION,
    /** 引力系数：弹簧力 = attraction ×（当前距离 - 理想边长）；越大边越收紧。 */
    val attraction: Double = DEFAULT_ATTRACTION,
    /** 边理想长度：引力在距离等于此值时为零。 */
    val restLength: Double = DEFAULT_REST_LENGTH,
    /** 速度保留率（阻尼）：∈ (0,1]；越小衰减越快、越不易振荡，但收敛也越慢。 */
    val damping: Double = DEFAULT_DAMPING,
    /** 稳定判据：本步最大位移低于此值即收步。 */
    val stabilityEps: Double = DEFAULT_STABILITY_EPS,
    /** 超步上限：超过仍未稳定则返回 StepLimit，避免无限迭代。 */
    val maxSteps: Int = DEFAULT_MAX_STEPS,
    /** 超大图阈值：节点数超过即走环形降级，避开 O(n²) 两两斥力。 */
    val hugeNodeThreshold: Int = DEFAULT_HUGE_NODE_THRESHOLD,
    /** 速度帽：单步位移上限，防初始堆叠合力爆发散。 */
    val maxVelocity: Double = DEFAULT_MAX_VELOCITY,
    /** 重合判定阈值：距离小于此值按重合点处理。 */
    val coincidenceEps: Double = DEFAULT_COINCIDENCE_EPS,
    /** 重合点分离基准距离：重合对先推到此距离以上，再交给正常斥力。 */
    val minSeparation: Double = DEFAULT_MIN_SEPARATION,
) {
    companion object {
        /** 默认配置实例；单测可调参拷贝（copy）后传入。 */
        val Default: RelationForceConfig = RelationForceConfig()

        const val DEFAULT_REPULSION: Double = 80.0
        const val DEFAULT_ATTRACTION: Double = 0.1
        const val DEFAULT_REST_LENGTH: Double = 100.0
        const val DEFAULT_DAMPING: Double = 0.85
        const val DEFAULT_STABILITY_EPS: Double = 0.5
        const val DEFAULT_MAX_STEPS: Int = 200
        const val DEFAULT_HUGE_NODE_THRESHOLD: Int = 300
        const val DEFAULT_MAX_VELOCITY: Double = 80.0
        const val DEFAULT_COINCIDENCE_EPS: Double = 1e-9
        const val DEFAULT_MIN_SEPARATION: Double = 2.0
    }
}

/** 布局结果（sealed）：四种出口一一对应一条边界分支，禁 null、禁裸抛。 */
sealed class RelationLayoutResult {

    /** 迭代快照序列；Rejected 非法输入时可能为空列表。 */
    abstract val frames: List<RelationFrame>

    /** 稳定判据命中：最近一步最大位移 < stabilityEps，布局已收敛。 */
    data class Converged(
        override val frames: List<RelationFrame>,
        val steps: Int,
        val finalMaxDisplacement: Double,
    ) : RelationLayoutResult()

    /** 撞超步上限：仍在动但 maxSteps 已用尽；上层可决定是否续跑，本层不静默截断结论。 */
    data class StepLimit(
        override val frames: List<RelationFrame>,
        val steps: Int,
        val finalMaxDisplacement: Double,
    ) : RelationLayoutResult()

    /** 降级分支：超大图环形排布，未走力迭代；nodeCount 记录被降级的节点规模。 */
    data class Degraded(
        override val frames: List<RelationFrame>,
        val reason: DegradationReason,
        val nodeCount: Int,
    ) : RelationLayoutResult()

    /** 入口拒入：输入非法，未产出有效布局；reason 说明拒入原因。 */
    data class Rejected(
        override val frames: List<RelationFrame>,
        val reason: RejectionReason,
    ) : RelationLayoutResult()
}

/** 降级原因枚举（纯 JVM，无平台类型）。 */
enum class DegradationReason {
    /** 节点数超过超大图阈值，两两斥力不可承受，走环形兜底。 */
    TOO_MANY_NODES,
}

/** 拒入原因枚举（纯 JVM，无平台类型）。 */
enum class RejectionReason {
    /** 节点列表为空。 */
    EMPTY_GRAPH,

    /** 仅一个节点，无对偶力可算。 */
    SINGLE_NODE,

    /** 输入坐标含 NaN / ±Infinity。 */
    NON_FINITE_INPUT,

    /** 边下标越界（负或 ≥ 节点数）。 */
    EDGE_INDEX_OUT_OF_RANGE,

    /** 边两端指向同一节点（自环）。 */
    SELF_LOOP_EDGE,
}
