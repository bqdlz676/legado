package io.legado.app.core.text.layout.graph

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 力导向关系边：两端为节点下标，[strength] ∈ [0,1]，越大弹簧拉得越紧。
 */
data class ForceEdge(
    val a: Int,
    val b: Int,
    val strength: Double,
)

/**
 * 一帧力导向步进结果快照。
 *
 * @property nodes 步进后的节点坐标；权重 / 圈层 / 原钳制留痕不变。
 * @property totalDisplacement 本帧各节点位移欧氏长度之和，供上层做收敛判定。
 * @property repelSkipped 斥力系数 ≤0 的留痕：该力整帧跳过，仍照算弹簧与阻尼。
 * @property springSkipped 弹簧系数 ≤0 的留痕。
 * @property dampingSkipped 阻尼系数 ≤0 的留痕：跳过阻尼即位移不衰减，上层须自知会振荡。
 * @property dtClamped 帧长曾越 [0,64]ms 被钳制的留痕；越界帧长会放大或压垮单帧位移。
 */
data class ForceStepResult(
    val nodes: List<GraphNode>,
    val totalDisplacement: Double,
    val repelSkipped: Boolean,
    val springSkipped: Boolean,
    val dampingSkipped: Boolean,
    val dtClamped: Boolean,
)

/**
 * 力导向单帧步进内核：两两斥力 + 边弹簧 + 阻尼衰减，纯 JVM 纯函数，不持有速度场与画布。
 *
 * 为什么只出一帧：收敛与否由上层按 [ForceStepResult.totalDisplacement] 判据决定，
 * 本件不内置迭代上限与稳定阈值；圈层归 [RingLayout] 定，边取舍归 [EdgePrune] 定。
 */
object ForceStep {

    /** 基准帧长（ms）：帧长折算到位移的比例尺，dt 按此缩放，保证不同帧率下一步进幅度可比。 */
    private const val FRAME_MS = 16.0

    /** 帧长上下限（ms）：0 为静止帧，64 为单帧位移帽；越界先钳再算。 */
    private const val MIN_DT_MS = 0.0
    private const val MAX_DT_MS = 64.0

    /** 弹簧理想边长（px）：偏离此距离才产生拉力，重合边零向量不加力。 */
    private const val REST_LENGTH = 100.0

    /** 重合距离阈值：小于此值视为坐标重合，斥力方向改用黄金角确定性派生，不用随机数。 */
    private const val COINCIDENCE_EPS = 1e-6

    /** 黄金角（rad）：重合点互斥方向按下标等差铺开，同输入两次跑出同一方向。 */
    private const val GOLDEN_ANGLE = 2.399963229728653

    /** 斥力分母保护：距离极近时斥力封顶，避免除零爆冲。 */
    private const val REPEL_FLOOR = 1e-3

    /**
     * @param nodes 待步进节点；坐标为上一帧位置，入参列表不改写。
     * @param edges 关系边；下标越界、自环、强度非有限的边整边跳过。
     * @param dtMs 本帧时长（ms）；钳到 [0,64]，越界置 [ForceStepResult.dtClamped]。
     * @param repelK 斥力系数；≤0 整帧跳过斥力并置 [ForceStepResult.repelSkipped]。
     * @param springK 弹簧系数；≤0 整帧跳过弹簧并置 [ForceStepResult.springSkipped]。
     * @param damping 阻尼系数（0,1] 衰减上一方向位移；≤0 跳过阻尼并置 [ForceStepResult.dampingSkipped]。
     */
    fun step(
        nodes: List<GraphNode>,
        edges: List<ForceEdge>,
        dtMs: Double,
        repelK: Double,
        springK: Double,
        damping: Double,
    ): ForceStepResult {
        val dtClamped = dtMs < MIN_DT_MS || dtMs > MAX_DT_MS
        val dt = dtMs.coerceIn(MIN_DT_MS, MAX_DT_MS)
        val dtScale = dt / FRAME_MS

        val repelSkipped = repelK <= 0.0
        val springSkipped = springK <= 0.0
        val dampingSkipped = damping <= 0.0

        val fx = DoubleArray(nodes.size)
        val fy = DoubleArray(nodes.size)

        if (!repelSkipped) {
            accumulateRepulsion(nodes, repelK, fx, fy)
        }
        if (!springSkipped) {
            accumulateSprings(nodes, edges, springK, fx, fy)
        }

        var totalDisplacement = 0.0
        val moved = nodes.mapIndexed { index, node ->
            var dx = fx[index] * dtScale
            var dy = fy[index] * dtScale
            if (!dampingSkipped) {
                dx *= damping
                dy *= damping
            }
            val nextX = node.x + dx
            val nextY = node.y + dy
            totalDisplacement += hypot(dx, dy)
            // 非有限坐标兜底：本帧力算爆时退回上一有限位置，不带 NaN 进下一帧。
            val safeX = if (nextX.isFinite()) nextX else node.x
            val safeY = if (nextY.isFinite()) nextY else node.y
            node.copy(x = safeX, y = safeY)
        }

        return ForceStepResult(
            nodes = moved,
            totalDisplacement = totalDisplacement,
            repelSkipped = repelSkipped,
            springSkipped = springSkipped,
            dampingSkipped = dampingSkipped,
            dtClamped = dtClamped,
        )
    }

    /** 两两斥力：距离越近推得越开；重合点按下标黄金角方向分开。 */
    private fun accumulateRepulsion(
        nodes: List<GraphNode>,
        repelK: Double,
        fx: DoubleArray,
        fy: DoubleArray,
    ) {
        for (i in nodes.indices) {
            for (j in i + 1 until nodes.size) {
                val a = nodes[i]
                val b = nodes[j]
                val dx = a.x - b.x
                val dy = a.y - b.y
                val d = hypot(dx, dy)
                if (d < COINCIDENCE_EPS) {
                    val angle = i * GOLDEN_ANGLE
                    val ux = cos(angle)
                    val uy = sin(angle)
                    fx[i] += ux * repelK
                    fy[i] += uy * repelK
                    fx[j] -= ux * repelK
                    fy[j] -= uy * repelK
                } else {
                    val ux = dx / d
                    val uy = dy / d
                    val force = repelK / (d * d + REPEL_FLOOR)
                    fx[i] += ux * force
                    fy[i] += uy * force
                    fx[j] -= ux * force
                    fy[j] -= uy * force
                }
            }
        }
    }

    /** 边弹簧：偏离理想边长即互相拉近 / 推远，强度调制拉力大小；坏边整边跳过。 */
    private fun accumulateSprings(
        nodes: List<GraphNode>,
        edges: List<ForceEdge>,
        springK: Double,
        fx: DoubleArray,
        fy: DoubleArray,
    ) {
        for (edge in edges) {
            if (edge.a == edge.b) continue
            if (edge.a !in nodes.indices || edge.b !in nodes.indices) continue
            if (!edge.strength.isFinite()) continue
            val a = nodes[edge.a]
            val b = nodes[edge.b]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val d = hypot(dx, dy)
            if (d < COINCIDENCE_EPS) continue
            val ux = dx / d
            val uy = dy / d
            val strength = edge.strength.coerceIn(0.0, 1.0)
            val force = springK * strength * (d - REST_LENGTH)
            fx[edge.a] += ux * force
            fy[edge.a] += uy * force
            fx[edge.b] -= ux * force
            fy[edge.b] -= uy * force
        }
    }
}
