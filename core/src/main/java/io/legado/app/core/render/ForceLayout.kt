package io.legado.app.core.render

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * FU-126 力导向布局（确定性，Fruchterman-Reingold 简化版；纯 JVM 纯计算，零平台依赖）。
 *
 * 〔干什么〕把节点身份清单与关系边清单摆到一张宽 × 高的画布上：两两斥力摊开、连边弹簧
 * 拉近、温度逐轮线性降温，轮末做最小间距松弛并把坐标钳制在画布内。节点样式、连线绘制、
 * 拖拽交互、视图状态一律不在本件；消费方只按 [FPoint] 坐标自贴画布。
 *
 * 〔确定性来源——必须保留〕初值不使用任何随机数：按节点输入下标顺序把节点均布在同一圆周
 * 上（正上方起顺时针，半径取短边四分之一）；重合点的分离方向由下标与黄金角派生，不读
 * 时钟、不取随机种子、不依赖可变全局。同一输入（节点清单顺序、边清单顺序、宽高、迭代
 * 次数）两次调用逐点相等；输入顺序不同结果可能不同，「确定性」指同输入同输出。
 *
 * 〔算法口径〕
 *  - 斥力：F_rep = k² / d，距离越近推开越强；k = √(画布面积 / 节点数)；
 *  - 引力：F_attr = d² / k × weight，连边把两端拉近，权重越大拉得越紧；
 *  - 温度：每轮 temp = t0 × (1 − round / rounds) 线性降温，t0 取短边 0.1；
 *  - 单步位移：每节点合力向量先按长度封顶到本轮温度（方向不变、等比缩放），再叠加到旧坐标；
 *  - 轮末：先把位移后坐标钳制到 [0, width] × [0, height]，再做一轮最小间距松弛。
 *
 * 〔边界口径〕
 *  - 空节点表 → 空图；单节点 → 落画布正中心；
 *  - 无边 → 只出圆周均布坐标，不进力迭代；
 *  - 重复边按 weight 汇总（端点无序归一，权重累加）；自环边丢弃；引用未知节点的边丢弃；
 *  - 宽 / 高非有限或非正按 1 兜底；迭代次数 <1 按 1 轮收口；本件不抛穿透。
 */

/** 节点输入：身份键；坐标由本件按圆周初值与迭代算出，调用方不给起点。 */
data class FNode(val id: String)

/**
 * 关系边输入。
 *
 * @param a 端点节点 id。
 * @param b 端点节点 id。
 * @param weight 边权重；重复边按权重汇总，自环边丢弃。
 */
data class FEdge(val a: String, val b: String, val weight: Float = 1f)

/** 布局后的节点坐标（不可变纯数据）。 */
data class FPoint(val x: Float, val y: Float)

/** 汇总后的内部边：键已规整，权重已累加；不外露给调用方。 */
private data class AggEdge(val a: String, val b: String, val weight: Float)

/**
 * 跑一次力导向布局。
 *
 * @param nodes 节点身份清单；顺序即圆周初值顺序。
 * @param edges 关系边；重复边按权重汇总，自环边丢弃。
 * @param width 画布宽（坐标上限）。
 * @param height 画布高（坐标上限）。
 * @param iterations 迭代轮数；默认 300；<1 按 1 轮收口。
 * @return 节点 id → 坐标快照；空节点表返回空 Map。
 */
fun layout(
    nodes: List<FNode>,
    edges: List<FEdge>,
    width: Float,
    height: Float,
    iterations: Int = 300,
): Map<String, FPoint> {
    if (nodes.isEmpty()) return emptyMap()

    val safeWidth = if (width.isFinite() && width > 0f) width else 1f
    val safeHeight = if (height.isFinite() && height > 0f) height else 1f

    // 同 id 重复出现时保留首次出现的位置，顺序即圆周顺序；结果仍由输入决定。
    val ids = LinkedHashSet<String>().apply { nodes.forEach { add(it.id) } }.toList()

    if (ids.size == 1) {
        return mapOf(ids.first() to FPoint(safeWidth / 2f, safeHeight / 2f))
    }

    val aggregated = aggregateEdges(edges)
    val xs = FloatArray(ids.size)
    val ys = FloatArray(ids.size)
    seedCircle(ids.size, safeWidth, safeHeight, xs, ys)

    // 无边：圆周均布即终态，不进力迭代（规格边界口径）。
    if (aggregated.isEmpty()) {
        return points(ids, xs, ys)
    }

    val indexById = ids.withIndex().associate { it.value to it.index }
    val links = aggregated.mapNotNull { edge ->
        val a = indexById[edge.a] ?: return@mapNotNull null
        val b = indexById[edge.b] ?: return@mapNotNull null
        Triple(a, b, edge.weight)
    }
    if (links.isEmpty()) return points(ids, xs, ys)

    val k = sqrt((safeWidth * safeHeight / ids.size).toFloat()).toFloat()
    val minDist = k * SPACING_RELATIVE
    val t0 = minOf(safeWidth, safeHeight) * TEMP_RELATIVE
    val rounds = if (iterations < 1) 1 else iterations

    for (round in 0 until rounds) {
        // 温度线性降温：末轮温度趋零，坐标只收敛不再漂移。
        val temp = t0 * (1f - round.toFloat() / rounds)
        val fx = FloatArray(ids.size)
        val fy = FloatArray(ids.size)

        accumulateRepulsion(xs, ys, fx, fy, k)
        accumulateAttraction(xs, ys, links, fx, fy, k)

        for (i in ids.indices) {
            // 单步位移向量长度封顶到当前温度：方向保角等比缩放，防强引力首轮过冲对撞后被斥力
            // 反弹到画布边、振荡停在远端（重边被算得比轻边更远的根因）。
            val disp = hypot(fx[i], fy[i]).toFloat()
            val stepScale = when {
                disp <= temp || disp == 0f -> 1f
                else -> temp / disp
            }
            var nx = xs[i] + fx[i] * stepScale
            var ny = ys[i] + fy[i] * stepScale
            nx = nx.coerceIn(0f, safeWidth)
            ny = ny.coerceIn(0f, safeHeight)
            xs[i] = nx
            ys[i] = ny
        }
        relaxSpacing(xs, ys, minDist)
    }

    return points(ids, xs, ys)
}

// ---- 内部实现 ----

/** 圆周初值：下标 i 对应角度均布，正上方起顺时针；半径取画布短边四分之一。 */
private fun seedCircle(
    n: Int,
    width: Float,
    height: Float,
    xs: FloatArray,
    ys: FloatArray,
) {
    val cx = width / 2f
    val cy = height / 2f
    val radius = minOf(width, height) / CIRCLE_RADIUS_DIVISOR
    for (i in 0 until n) {
        val angle = 2.0 * Math.PI * i / n - Math.PI / 2.0
        xs[i] = (cx + radius * cos(angle)).toFloat()
        ys[i] = (cy + radius * sin(angle)).toFloat()
    }
}

/** 两两斥力：F_rep = k²/d，距离越近推开越强；重合点按下标派生方向，不用随机数。 */
private fun accumulateRepulsion(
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
            var d = hypot(dx, dy).toFloat()
            if (d < COINCIDENT_EPS) {
                // 重合点：方向由下标 × 黄金角派生（确定性，无随机），先推到最小分离距离以上。
                val angle = i * GOLDEN_ANGLE + j * INDEX_STEP
                dx = cos(angle).toFloat()
                dy = sin(angle).toFloat()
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

/** 边引力（弹簧）：F_attr = d²/k × weight；重合边零向量不加力。 */
private fun accumulateAttraction(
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
        val d = hypot(dx, dy).toFloat()
        if (d < COINCIDENT_EPS) continue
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
private fun relaxSpacing(xs: FloatArray, ys: FloatArray, minDist: Float) {
    val n = xs.size
    for (i in 0 until n) {
        for (j in i + 1 until n) {
            val dx = xs[j] - xs[i]
            val dy = ys[j] - ys[i]
            val d = hypot(dx, dy).toFloat()
            if (d >= minDist || d < COINCIDENT_EPS) continue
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
private fun points(ids: List<String>, xs: FloatArray, ys: FloatArray): Map<String, FPoint> =
    ids.mapIndexed { i, id -> id to FPoint(xs[i], ys[i]) }.toMap()

/** 重复边汇总：端点无序归一，权重累加；自环边丢弃。 */
private fun aggregateEdges(edges: List<FEdge>): List<AggEdge> {
    val weight = HashMap<Pair<String, String>, Float>()
    for (edge in edges) {
        if (edge.a == edge.b) continue
        val key = if (edge.a <= edge.b) edge.a to edge.b else edge.b to edge.a
        weight[key] = (weight[key] ?: 0f) + edge.weight
    }
    return weight.map { (key, w) -> AggEdge(key.first, key.second, w) }
        .sortedWith(compareBy({ it.a }, { it.b }))
}

/** 重合判定阈值：距离小于此值按重合点处理，避免零向量除零。 */
private const val COINCIDENT_EPS: Float = 1e-6f

/** 重合点分离基准距离：重合对先推到此距离以上，再交给正常斥力。 */
private const val COINCIDENT_MIN_DIST: Float = 2f

/** 黄金角（弧度）：重合点派生方向用，相邻下标错开角度，避免同向堆叠。 */
private const val GOLDEN_ANGLE: Double = 2.399963229728653

/** 重合点方向的序号步长（弧度）：与黄金角叠加，保证 i/j 互换时方向仍不同。 */
private const val INDEX_STEP: Double = 0.7

/** 最小间距相对系数：松弛目标距离取 k 的 0.2 倍。 */
private const val SPACING_RELATIVE: Float = 0.2f

/** 初温相对系数：初始温度取画布短边的 0.1。 */
private const val TEMP_RELATIVE: Float = 0.1f

/** 圆周半径除数：半径取短边的 1/4。 */
private const val CIRCLE_RADIUS_DIVISOR: Float = 4f
