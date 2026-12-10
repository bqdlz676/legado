package io.legado.app.core.a2.quad2

/** 二维点。 */
data class QPoint(val x: Double, val y: Double)

/** 轴对齐矩形边界。 */
data class QBounds(
    val xMin: Double,
    val yMin: Double,
    val xMax: Double,
    val yMax: Double,
) {
    /** 矩形宽；负值由查询层判非法，构建层不依赖宽高做判定。 */
    val width: Double get() = xMax - xMin

    /** 矩形高。 */
    val height: Double get() = yMax - yMin

    /** 点是否落在矩形内（含边界）。 */
    fun contains(x: Double, y: Double): Boolean =
        x >= xMin && x <= xMax && y >= yMin && y <= yMax
}

/**
 * 四叉树节点。
 *
 * @param bounds 节点覆盖的矩形
 * @param depth 节点深度，根为 0
 * @param points 叶子收纳的点；内部节点为空列表
 * @param children 四个子节点；null 表示本节点是叶子
 */
class QNode(
    val bounds: QBounds,
    val depth: Int,
    val points: List<QPoint>,
    val children: List<QNode>?,
) {
    /** 是否叶子：无子节点即叶子。 */
    val isLeaf: Boolean get() = children == null
}

/**
 * 四叉树构建结果。
 *
 * @param root 树根；输入点集为空时仍返回空叶子，便于查询层统一遍历
 * @param invalid 容量 ≤0 判非法，已兜底取 1
 * @param onSplitCount 落在分裂线上、归右侧/下侧的点次数
 * @param depthCappedCount 触达最大深度后留在叶子里的点次数
 */
data class TreeBuild(
    val root: QNode?,
    val invalid: Boolean,
    val onSplitCount: Long,
    val depthCappedCount: Long,
)

/**
 * 四叉树构建器：按容量分裂，超容量的点向下分发到四个象限。
 *
 * 为什么分裂线归右侧/下侧：边界归属必须二选一，若左右都不收会丢点；统一归
 * 右（x >= midX）、归下（y >= midY），象限划分确定可复现。
 */
object QuadTree {

    /** 构建计数器：分裂线与深度封顶事件就地累加，避免递归返回多值。 */
    private class Counters {
        var onSplit: Long = 0L
        var depthCapped: Long = 0L
    }

    /** 由点集范围推断外接矩形；空集退化为单位矩形，避免除零与空边界。 */
    fun boundsOf(points: List<QPoint>): QBounds {
        if (points.isEmpty()) return QBounds(0.0, 0.0, 1.0, 1.0)
        val xs = points.map { it.x }
        val ys = points.map { it.y }
        return QBounds(xs.min(), ys.min(), xs.max(), ys.max())
    }

    /** 便捷重载：边界由点集推断。 */
    fun build(points: List<QPoint>, capacity: Int, maxDepth: Int): TreeBuild =
        build(points, capacity, maxDepth, boundsOf(points))

    /**
     * 构建四叉树。
     *
     * @param points 待入树的点
     * @param capacity 叶子容量；≤0 判 invalid 兜底取 1
     * @param maxDepth 最大深度；触顶后余点留叶子，标 depthCapped
     * @param bounds 根节点外接矩形
     */
    fun build(points: List<QPoint>, capacity: Int, maxDepth: Int, bounds: QBounds): TreeBuild {
        val invalid = capacity <= 0
        val effCapacity = if (invalid) 1 else capacity
        val counters = Counters()
        val root = split(bounds, 0, points, effCapacity, maxDepth, counters)
        return TreeBuild(
            root = root,
            invalid = invalid,
            onSplitCount = counters.onSplit,
            depthCappedCount = counters.depthCapped,
        )
    }

    /** 递归分裂：超容量才下钻，否则收成叶子；触顶不再分裂。 */
    private fun split(
        bounds: QBounds,
        depth: Int,
        pts: List<QPoint>,
        capacity: Int,
        maxDepth: Int,
        counters: Counters,
    ): QNode {
        if (pts.size <= capacity) {
            return QNode(bounds, depth, pts, null)
        }
        if (depth >= maxDepth) {
            // 深度封顶：余点不再下钻，全部留在当前叶子并计入 depthCapped。
            counters.depthCapped += pts.size.toLong()
            return QNode(bounds, depth, pts, null)
        }
        val midX = (bounds.xMin + bounds.xMax) / 2.0
        val midY = (bounds.yMin + bounds.yMax) / 2.0
        val buckets = List(4) { mutableListOf<QPoint>() }
        for (p in pts) {
            if (p.x == midX || p.y == midY) counters.onSplit++
            val col = if (p.x >= midX) 1 else 0
            val row = if (p.y >= midY) 1 else 0
            buckets[row * 2 + col].add(p)
        }
        val children = listOf(
            split(QBounds(bounds.xMin, bounds.yMin, midX, midY), depth + 1, buckets[0], capacity, maxDepth, counters),
            split(QBounds(midX, bounds.yMin, bounds.xMax, midY), depth + 1, buckets[1], capacity, maxDepth, counters),
            split(QBounds(bounds.xMin, midY, midX, bounds.yMax), depth + 1, buckets[2], capacity, maxDepth, counters),
            split(QBounds(midX, midY, bounds.xMax, bounds.yMax), depth + 1, buckets[3], capacity, maxDepth, counters),
        )
        return QNode(bounds, depth, emptyList(), children)
    }
}
