package io.legado.app.core.component

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * FU-126 力导向布局计算（Fruchterman-Reingold 简化版，纯 JVM 不涉渲染；对照组 2 号件）：
 * 输入节点 / 边 / 宽 / 高 / 迭代次数，输出每节点坐标。节点样式、连线绘制、拖拽交互
 * 一律不在本件；消费方按 [FPoint2] 坐标自贴画布。
 *
 * 〔对照组说明〕同域既有 relation/ForceLayoutStepper、globe/RelationForceLayout、
 * text/layout/graph/ForceStep+OverlapShift 三件力导向内核各有输入面与降级口径；
 * 本件按规格契约另立一份 FR 简化对照实现，圆周确定性初值、线性降温、边界钳制与
 * 最小间距松弛自成闭环，与既有件并存对照，互不改写。
 *
 * 〔确定性来源〕初值不用随机数：按节点输入顺序均布在圆周上；重合点推开方向由下标
 * 派生；全程不读时钟、不用随机种子。同输入两次调用逐点相等。
 *
 * 〔算法口径〕每轮温度线性降温；两两斥力摊开，连边弹簧拉近；轮末做最小间距松弛，
 * 再把坐标钳制在 [0, width] × [0, height] 内。重复边按权重汇总，自环边丢弃。
 *
 * 〔边界口径〕空节点表返回空图；单节点落画布中心；无边只出圆周均布坐标、不进迭代；
 * 宽高非有限或非正按 1 兜底，不抛穿透。
 */
object ForceLayout2 {

    /** 默认迭代次数；调用方可覆盖，本层不擅自加码也不提前收步。 */
    const val DEFAULT_ITERATIONS2: Int = 300

    /**
     * 布局入口（2 号对照形）。
     *
     * @param nodes 节点身份清单；顺序即圆周初值顺序，同输入顺序不同结果可能不同（确定性
     *   指「同输入同输出」，不指与输入顺序无关）。
     * @param edges 关系边；重复边按权重汇总，自环边丢弃。
     * @param width 画布宽（坐标上限）。
     * @param height 画布高（坐标上限）。
     * @param iterations 迭代轮数；<1 按 1 轮收口。
     */
    fun layout2(
        nodes: List<FNode2>,
        edges: List<FEdge2>,
        width: Float,
        height: Float,
        iterations: Int = DEFAULT_ITERATIONS2,
    ): Map<String, FPoint2> {
        if (nodes.isEmpty()) return emptyMap()

        val safeWidth = if (width.isFinite() && width > 0f) width else 1f
        val safeHeight = if (height.isFinite() && height > 0f) height else 1f
        val ids = nodes.map { it.id }

        if (ids.size == 1) {
            val center = FPoint2(safeWidth / 2f, safeHeight / 2f)
            return mapOf(ids.first() to center)
        }

        val aggregated = aggregateEdges2(edges)
        val xs = FloatArray(ids.size)
        val ys = FloatArray(ids.size)
        seedCircle2(ids.size, safeWidth, safeHeight, xs, ys)

        if (aggregated.isEmpty()) {
            return points2(ids, xs, ys)
        }

        val indexById = ids.withIndex().associate { it.value to it.index }
        val linkList = aggregated.mapNotNull { edge ->
            val a = indexById[edge.a] ?: return@mapNotNull null
            val b = indexById[edge.b] ?: return@mapNotNull null
            Triple(a, b, edge.weight)
        }

        val k = sqrt((safeWidth * safeHeight / ids.size).toFloat())
        val minDist = k * 0.2f
        val t0 = minOf(safeWidth, safeHeight) * 0.1f
        val rounds = if (iterations < 1) 1 else iterations

        for (round in 0 until rounds) {
            val temp = t0 * (1f - round.toFloat() / rounds)
            val fx = FloatArray(ids.size)
            val fy = FloatArray(ids.size)

            accumulateRepulsion2(xs, ys, fx, fy, k)
            accumulateAttraction2(xs, ys, linkList, fx, fy, k)

            for (i in ids.indices) {
                var nx = xs[i] + fx[i] * temp
                var ny = ys[i] + fy[i] * temp
                nx = nx.coerceIn(0f, safeWidth)
                ny = ny.coerceIn(0f, safeHeight)
                xs[i] = nx
                ys[i] = ny
            }
            relaxSpacing2(xs, ys, minDist)
        }

        return points2(ids, xs, ys)
    }

    // ---- 内部实现 ----

    /** 圆周初值：下标 i 对应角度均布，正上方起顺时针；半径取画布短边四分之一。 */
    private fun seedCircle2(
        n: Int,
        width: Float,
        height: Float,
        xs: FloatArray,
        ys: FloatArray,
    ) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(width, height) / 4f
        for (i in 0 until n) {
            val angle = 2.0 * Math.PI * i / n - Math.PI / 2.0
            xs[i] = (cx + radius * cos(angle)).toFloat()
            ys[i] = (cy + radius * sin(angle)).toFloat()
        }
    }

    /** 两两斥力：F_rep = k²/d，距离越近推开越强；重合点按下标派生方向，不用随机数。 */
    private fun accumulateRepulsion2(
        xs: FloatArray,
        ys: FloatArray,
        fx: FloatArray,
        fy: FloatArray,
        k: Float,
    ) {
        val n = xs.size
        val k2 = k * k
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                var dx = xs[j] - xs[i]
                var dy = ys[j] - ys[i]
                var d = hypot(dx, dy)
                if (d < COINCIDENT_EPS2) {
                    val angle = i * GOLDEN_ANGLE2 + j * INDEX_STEP2
                    dx = cos(angle).toFloat()
                    dy = sin(angle).toFloat()
                    d = COINCIDENT_MIN_DIST2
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

    /** 边引力（弹簧）：F_attr = d²/k × weight；重合边零向量不加力。 */
    private fun accumulateAttraction2(
        xs: FloatArray,
        ys: FloatArray,
        links: List<Triple<Int, Int, Float>>,
        fx: FloatArray,
        fy: FloatArray,
        k: Float,
    ) {
        for ((a, b, weight) in links) {
            val dx = xs[b] - xs[a]
            val dy = ys[b] - ys[a]
            val d = hypot(dx, dy)
            if (d < COINCIDENT_EPS2) continue
            val ux = dx / d
            val uy = dy / d
            val pull = d * d / k * weight
            fx[a] += pull * ux
            fy[a] += pull * uy
            fx[b] -= pull * ux
            fy[b] -= pull * uy
        }
    }

    /** 最小间距松弛：近于 minDist 的对沿轴线推开到 minDist；不迭代收敛，一轮到位。 */
    private fun relaxSpacing2(xs: FloatArray, ys: FloatArray, minDist: Float) {
        val n = xs.size
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val dx = xs[j] - xs[i]
                val dy = ys[j] - ys[i]
                val d = hypot(dx, dy)
                if (d >= minDist || d < COINCIDENT_EPS2) continue
                val push = (minDist - d) / 2f
                val ux = dx / d
                val uy = dy / d
                xs[i] -= push * ux
                ys[i] -= push * uy
                xs[j] += push * ux
                ys[j] += push * uy
            }
        }
    }

    /** 汇总输出坐标快照。 */
    private fun points2(ids: List<String>, xs: FloatArray, ys: FloatArray): Map<String, FPoint2> =
        ids.mapIndexed { i, id -> id to FPoint2(xs[i], ys[i]) }.toMap()

    /** 重复边汇总：键字典序规整，权重累加；自环边丢弃。供单测直接对账。 */
    internal fun aggregateEdges2(edges: List<FEdge2>): List<AggEdge2> {
        val weight = HashMap<Pair<String, String>, Float>()
        for (edge in edges) {
            if (edge.a == edge.b) continue
            val key = if (edge.a <= edge.b) edge.a to edge.b else edge.b to edge.a
            weight[key] = (weight[key] ?: 0f) + edge.weight
        }
        return weight.map { (key, w) -> AggEdge2(key.first, key.second, w) }
            .sortedWith(compareBy({ it.a }, { it.b }))
    }

    /** 重合判定阈值：距离小于此值按重合点处理，避免零向量除零。 */
    private const val COINCIDENT_EPS2: Float = 1e-6f

    /** 重合点分离基准距离：重合对先推到此距离以上，再交给正常斥力。 */
    private const val COINCIDENT_MIN_DIST2: Float = 2f

    /** 黄金角（弧度）：重合点派生方向用，相邻下标错开角度，避免同向堆叠。 */
    private const val GOLDEN_ANGLE2: Double = 2.399963229728653

    /** 重合点方向的序号步长（弧度）：与黄金角叠加，保证 i/j 互换时方向仍不同。 */
    private const val INDEX_STEP2: Double = 0.7
}

/** 节点输入：身份键；坐标由本件按圆周初值与迭代算出，调用方不给起点。 */
data class FNode2(val id: String)

/**
 * 关系边输入（2 号对照形）。
 *
 * @param a 端点节点 id。
 * @param b 端点节点 id。
 * @param weight 边权重；重复边按权重汇总，自环边丢弃。
 */
data class FEdge2(val a: String, val b: String, val weight: Float = 1f)

/** 布局后的节点坐标（不可变纯数据，2 号对照形）。 */
data class FPoint2(val x: Float, val y: Float)

/** 汇总后的内部边：键已规整，权重已累加；不外露给调用方。 */
internal data class AggEdge2(val a: String, val b: String, val weight: Float)
