package io.legado.app.core.relation

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 关系图力导向迭代步进器：给定节点、连边与初始坐标，跑调用方指定步数的力导向迭代，
 * 输出新坐标与是否已收敛的标记；只算坐标，不绘制任何节点与连线。
 *
 * 为什么存在：人物关系卡弹出前需要一个纯 JVM、可单测、确定性的布局内核——斥力摊开、
 * 弹簧拉近、阻尼衰减、位移钳位、边界收口全部在本件闭环；节点样式、连线渲染、拖拽交互
 * 一律不在本件。core/globe 既有 D14 内核面向三维投影，本件是二维卡片关系图的独立步进
 * 内核，不复制其实现。
 *
 * 边界口径（对齐 core 纯净约定：禁 null、禁静默降级、禁空白态，异常输入进 sealed 结果）：
 *  - 无节点 / 节点 id 重复 / 边指向不存在节点 / 坐标 NaN·Inf / k 非法 / 超量 → [ForceLayoutResult.Rejected]；
 *  - 合法输入 → [ForceLayoutResult.Stepped]，带新坐标、收敛标记、本步最大位移与步数。
 *
 * 确定性：全程不读时钟、不用随机数；重合点推开方向由节点下标派生，同输入两次跑出逐点一致的坐标。
 */
object ForceLayoutStepper {

    /**
     * 跑一次（或调用方指定步数的）力导向迭代。
     *
     * @param nodes 节点身份与初始二维坐标；坐标由调用方给定，本层不造随机起点
     * @param edges 关系边，两端为节点 id；悬空边入口即拒，不静默跳过、不把未知 id 当孤立点
     * @param bounds 画布边界矩形；每个节点迭代后钳入其中，钳过的留痕到 [ForcePoint.clamped]
     * @param iterations 迭代步数；≥1，次数由调用方决定，本层不擅自加码也不提前收步
     * @param config 力常数 k / 阻尼 / 单步位移上限等集中配置，默认值见 [ForceLayoutConfig]
     * @return sealed 结果：合法输入走 [ForceLayoutResult.Stepped]，非法输入走 [ForceLayoutResult.Rejected]
     */
    fun step(
        nodes: List<ForceNode>,
        edges: List<ForceEdge>,
        bounds: ForceBounds,
        iterations: Int = DEFAULT_ITERATIONS,
        config: ForceLayoutConfig = ForceLayoutConfig.Default,
    ): ForceLayoutResult {
        // ① 无节点：没有可布的点，sealed 拒入，不返回空坐标清单兜底成空白态。
        if (nodes.isEmpty()) {
            return ForceLayoutResult.Rejected(RejectionReason.NO_NODES)
        }
        // ② 超量拒绝：节点数超过硬上限直接拒入，不进入 O(n²) 两两斥力，也不做环形降级兜底。
        if (nodes.size > config.maxNodes) {
            return ForceLayoutResult.Rejected(RejectionReason.OVER_LIMIT)
        }
        // ③ 重复节点 id：身份消歧失败，回显 id 会错位，入口即拒。
        val seenIds = HashSet<String>()
        for (node in nodes) {
            if (!seenIds.add(node.id)) {
                return ForceLayoutResult.Rejected(RejectionReason.DUPLICATE_NODE)
            }
        }
        // ④ 非有限坐标：NaN / ±Infinity 会沿合力链污染整轮迭代，入口即拒，不进迭代。
        if (nodes.any { !it.x.isFinite() || !it.y.isFinite() }) {
            return ForceLayoutResult.Rejected(RejectionReason.INVALID_INPUT)
        }
        // ⑤ 力常数非法：k ≤ 0 时弹簧力标度与斥力参考全部失真，拒入。
        if (!config.k.isFinite() || config.k <= 0.0) {
            return ForceLayoutResult.Rejected(RejectionReason.INVALID_INPUT)
        }
        // ⑥ 边界退化：矩形必须有限且左下不大于右上；否则钳位无意义，按入参非法拒入。
        if (!bounds.isFinite() || bounds.minX > bounds.maxX || bounds.minY > bounds.maxY) {
            return ForceLayoutResult.Rejected(RejectionReason.INVALID_INPUT)
        }
        // ⑦ 迭代步数非法：≤0 不产生任何坐标，按入参非法拒入，不静默按 1 步跑。
        if (iterations < 1) {
            return ForceLayoutResult.Rejected(RejectionReason.INVALID_INPUT)
        }
        // ⑧ 悬空边：边的任一端不在节点身份集合内，拒入；不把未知 id 静默挂成孤立点。
        for (edge in edges) {
            if (!seenIds.contains(edge.a) || !seenIds.contains(edge.b)) {
                return ForceLayoutResult.Rejected(RejectionReason.DANGLING_EDGE)
            }
        }

        return iterate(nodes, edges, bounds, iterations, config)
    }

    /** 力迭代主循环：每一步重算合力、乘阻尼、钳位移、收边界，最后汇总坐标与收敛标记。 */
    private fun iterate(
        nodes: List<ForceNode>,
        edges: List<ForceEdge>,
        bounds: ForceBounds,
        iterations: Int,
        config: ForceLayoutConfig,
    ): ForceLayoutResult {
        val n = nodes.size
        val xs = DoubleArray(n) { nodes[it].x }
        val ys = DoubleArray(n) { nodes[it].y }
        val ids = nodes.map { it.id }
        val indexById = ids.withIndex().associate { it.value to it.index }
        val edgePairs = edges.map { indexById.getValue(it.a) to indexById.getValue(it.b) }
        val clamped = BooleanArray(n)

        var maxDisplacement = 0.0
        var converged = false

        repeat(iterations) {
            val fx = DoubleArray(n)
            val fy = DoubleArray(n)
            accumulateRepulsion(xs, ys, fx, fy, config)
            accumulateAttraction(xs, ys, edgePairs, fx, fy, config)

            maxDisplacement = 0.0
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
                var hitBoundary = false
                // 边界钳位：孤立点与被挤到边缘的点一律收进矩形，钳过的留痕到 clamped[i]。
                if (nx < bounds.minX) {
                    nx = bounds.minX
                    hitBoundary = true
                }
                if (nx > bounds.maxX) {
                    nx = bounds.maxX
                    hitBoundary = true
                }
                if (ny < bounds.minY) {
                    ny = bounds.minY
                    hitBoundary = true
                }
                if (ny > bounds.maxY) {
                    ny = bounds.maxY
                    hitBoundary = true
                }

                xs[i] = nx
                ys[i] = ny
                clamped[i] = hitBoundary
                if (speed > maxDisplacement) maxDisplacement = speed
            }

            // 收敛判据：本步全体最大位移低于阈值即标记已收敛；步数仍按调用方给的跑完。
            converged = maxDisplacement < config.convergenceEps
        }

        val points = ids.mapIndexed { i, id -> ForcePoint(id, xs[i], ys[i], clamped[i]) }
        return ForceLayoutResult.Stepped(points, converged, maxDisplacement, iterations)
    }

    /** 两两斥力：F_rep = k²/d，距离越近推开越强；重合点按下标派生确定性方向分离。 */
    private fun accumulateRepulsion(
        xs: DoubleArray,
        ys: DoubleArray,
        fx: DoubleArray,
        fy: DoubleArray,
        config: ForceLayoutConfig,
    ) {
        val n = xs.size
        val k2 = config.k * config.k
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
                val repulsion = k2 / d
                fx[i] -= repulsion * ux
                fy[i] -= repulsion * uy
                fx[j] += repulsion * ux
                fy[j] += repulsion * uy
            }
        }
    }

    /** 边引力（弹簧）：F_attr = d²/k，仅连边生效；距离越远拉得越紧，重合边零向量不加力。 */
    private fun accumulateAttraction(
        xs: DoubleArray,
        ys: DoubleArray,
        edgePairs: List<Pair<Int, Int>>,
        fx: DoubleArray,
        fy: DoubleArray,
        config: ForceLayoutConfig,
    ) {
        for ((a, b) in edgePairs) {
            val dx = xs[b] - xs[a]
            val dy = ys[b] - ys[a]
            val d = hypot(dx, dy)
            if (d < COINCIDENT_EPS) continue
            val ux = dx / d
            val uy = dy / d
            val pull = d * d / config.k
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

    /** 默认迭代步数：调用方可覆盖；本层不擅自按多步跑。 */
    internal const val DEFAULT_ITERATIONS: Int = 1
}

/** 节点输入：id 身份 + 初始二维坐标；不可变，坐标由调用方给定（本层不造随机起点）。 */
data class ForceNode(
    val id: String,
    val x: Double,
    val y: Double,
)

/** 关系边输入：两端用节点 id 关联；悬空由入口校验拒绝，不把 id 解析下沉到迭代循环。 */
data class ForceEdge(
    val a: String,
    val b: String,
)

/** 画布边界矩形：节点坐标被钳入该矩形，孤立点不得飞出画布。 */
data class ForceBounds(
    val minX: Double,
    val minY: Double,
    val maxX: Double,
    val maxY: Double,
) {
    /** 四向边界坐标必须全部有限；退化矩形在入口被拒，不进迭代。 */
    fun isFinite(): Boolean =
        minX.isFinite() && minY.isFinite() && maxX.isFinite() && maxY.isFinite()
}

/** 布局后的节点坐标：clamped 留痕表示本步是否被边界矩形钳位过。 */
data class ForcePoint(
    val id: String,
    val x: Double,
    val y: Double,
    val clamped: Boolean,
)

/**
 * 力参数与阈值集中配置。阈值 / 系数全部钉在这一处，函数体内不散落魔法数；
 * 改调参只动本类，不碰迭代逻辑。
 */
data class ForceLayoutConfig(
    /** 力常数 k：斥力 k²/d 与弹簧 d²/k 的共同参考尺度；k ≤ 0 入口拒入。 */
    val k: Double = DEFAULT_K,
    /** 阻尼（合力保留率）：∈ (0,1]；越小衰减越快、越不易振荡，但收敛也越慢。 */
    val damping: Double = DEFAULT_DAMPING,
    /** 单步位移上限：一步移动距离不得超过此值，防初始堆叠合力爆发散。 */
    val maxStep: Double = DEFAULT_MAX_STEP,
    /** 收敛阈值：本步最大位移低于此值即标记已收敛。 */
    val convergenceEps: Double = DEFAULT_CONVERGENCE_EPS,
    /** 超量硬上限：节点数超过即拒入，避开 O(n²) 两两斥力。 */
    val maxNodes: Int = DEFAULT_MAX_NODES,
) {
    companion object {
        /** 默认配置实例；单测可调参拷贝（copy）后传入。 */
        val Default: ForceLayoutConfig = ForceLayoutConfig()

        const val DEFAULT_K: Double = 60.0
        const val DEFAULT_DAMPING: Double = 0.9
        const val DEFAULT_MAX_STEP: Double = 8.0
        const val DEFAULT_CONVERGENCE_EPS: Double = 0.5
        const val DEFAULT_MAX_NODES: Int = 2000
    }
}

/** 布局结果（sealed）：合法出口与五类拒入出口一一对应，禁 null、禁裸抛。 */
sealed class ForceLayoutResult {

    /** 合法迭代出口：全体新坐标 + 收敛标记 + 本步最大位移 + 实际跑的步数。 */
    data class Stepped(
        val points: List<ForcePoint>,
        val converged: Boolean,
        val maxDisplacement: Double,
        val iterations: Int,
    ) : ForceLayoutResult()

    /** 拒入出口：输入非法，未产出有效布局；reason 说明拒入原因。 */
    data class Rejected(
        val reason: RejectionReason,
    ) : ForceLayoutResult()
}

/** 拒入原因枚举（纯 JVM，无平台类型）。 */
enum class RejectionReason {
    /** 节点列表为空。 */
    NO_NODES,

    /** 节点 id 重复，身份消歧失败。 */
    DUPLICATE_NODE,

    /** 边指向集合中不存在的节点。 */
    DANGLING_EDGE,

    /** 入参非法：坐标 NaN/Inf、k ≤ 0、边界退化或步数非法。 */
    INVALID_INPUT,

    /** 节点数超过超量硬上限。 */
    OVER_LIMIT,
}
