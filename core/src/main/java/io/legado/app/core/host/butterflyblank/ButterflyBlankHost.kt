package io.legado.app.core.host.butterflyblank

import kotlin.math.hypot

/**
 * 空白研判宿主：对六种边界输入各返回确定对象，不返回 null、不抛异常。
 * 为什么判定顺序写死：空 → 全 NaN → 单只 → 静止 → 疏密，先排除退化情形再算距离，避免坏值进距离公式。
 * 适用条件：点位为同一坐标系；部分非有限值按有限子集继续研判，并打 PARTIAL_NAN 错误码。
 */
class ButterflyBlankHost {

    /** 主入口：按固定优先级归类空态，任一情形都有对应类别与数值；退化分支先于距离公式收口，外部不自行套邻距口径。 */
    fun handle(points: List<BlankPoint>, frameId: String): BlankFrame {
        // 空采样：直接归 EMPTY，距离记 0；适用条件：帧内尚未抓到任何点位。
        if (points.isEmpty()) {
            return BlankFrame(frameId, 0, 0.0, BlankStatus.EMPTY, BlankCode.EMPTY, "空采样")
        }
        // 先剔出有限子集；全被剔光即坐标全 NaN，归 ALL_NAN，不进距离计算。
        val finite = points.filter { it.x.isFinite() && it.y.isFinite() }
        if (finite.isEmpty()) {
            return BlankFrame(frameId, points.size, 0.0, BlankStatus.ALL_NAN, BlankCode.OK, "坐标全 NaN")
        }
        // 部分点位非有限：按有限子集继续研判，同时打 PARTIAL_NAN，上层可据此回看原始帧。
        val partialNan = finite.size < points.size
        val code = if (partialNan) BlankCode.PARTIAL_NAN else BlankCode.OK
        // 单只：有限子集只剩一个点，没有邻接关系，归 SINGLE，距离记 0。
        if (finite.size == 1) {
            return BlankFrame(frameId, finite.size, 0.0, BlankStatus.SINGLE, code, "单只")
        }
        // 静止：所有有限点坐标重合，邻近距离为 0，归 STILL，不按极密重复归类。
        if (isStill(finite)) {
            return BlankFrame(frameId, finite.size, 0.0, BlankStatus.STILL, code, "静止")
        }
        // 正常情形：算平均最近邻距离，按疏密阈值落 DENSE / SPARSE / NORMAL。
        val neighbor = meanNeighborDistance(finite)
        val status = when {
            neighbor <= BlankBound.DENSE_NEIGHBOR -> BlankStatus.DENSE
            neighbor >= BlankBound.SPARSE_NEIGHBOR -> BlankStatus.SPARSE
            else -> BlankStatus.NORMAL
        }
        return BlankFrame(frameId, finite.size, neighbor, status, code, "研判完成")
    }

    /** 静止判定：全部点位与首个点位坐标重合；容差为 0，坐标完全相等才算静止。 */
    fun isStill(points: List<BlankPoint>): Boolean {
        val first = points.first()
        return points.all { it.x == first.x && it.y == first.y }
    }

    /** 平均最近邻距离：每个点取到其余点的最短距离，再对所有点取平均。 */
    fun meanNeighborDistance(points: List<BlankPoint>): Double {
        if (points.size < 2) {
            return 0.0
        }
        var sum = 0.0
        for (i in points.indices) {
            sum += nearestDistance(points[i], points, i)
        }
        return sum / points.size
    }

    /** 单点到集合内其余点的最短距离；自身下标跳过，避免距离恒为 0 拉低均值。 */
    private fun nearestDistance(target: BlankPoint, points: List<BlankPoint>, selfIndex: Int): Double {
        var best = Double.POSITIVE_INFINITY
        for (j in points.indices) {
            if (j == selfIndex) {
                continue
            }
            val d = distance(target, points[j])
            if (d < best) {
                best = d
            }
        }
        return best
    }

    /** 两点欧氏距离；坐标系单位与阈值一致，跨坐标系比较前需先换算。 */
    fun distance(a: BlankPoint, b: BlankPoint): Double = hypot(b.x - a.x, b.y - a.y)

    /** 是否为异常空态：除 NORMAL 外都算异常，供告警与样本剔除使用。 */
    fun isAnomaly(frame: BlankFrame): Boolean = frame.status != BlankStatus.NORMAL

    /** 有限点计数只读封装：与 handle 同口径，上层清洗时不必再自行过滤。 */
    fun finiteCount(points: List<BlankPoint>): Int =
        points.count { it.x.isFinite() && it.y.isFinite() }

    /** 逐点最近邻距离序列：保留每个点的邻近距离，供定位挤成一团的局部区域。 */
    fun neighborSeries(points: List<BlankPoint>): List<Double> {
        val finite = points.filter { it.x.isFinite() && it.y.isFinite() }
        if (finite.size < 2) {
            return emptyList()
        }
        return finite.indices.map { i -> nearestDistance(finite[i], finite, i) }
    }

    /** 最密点下标：邻近距离最小的点；不足两点回 -1，不返回 null 下标。 */
    fun densestIndex(points: List<BlankPoint>): Int {
        val series = neighborSeries(points)
        if (series.isEmpty()) {
            return -1
        }
        return series.indexOf(series.minOrNull() ?: 0.0)
    }

    /** 坐标是否全部落在给定矩形内：越界帧单独标记，避免把出界误判成疏密。 */
    fun withinBounds(
        points: List<BlankPoint>,
        xMin: Double,
        xMax: Double,
        yMin: Double,
        yMax: Double
    ): Boolean {
        val finite = points.filter { it.x.isFinite() && it.y.isFinite() }
        return finite.all { it.x in xMin..xMax && it.y in yMin..yMax }
    }

    /** 有限点重心：x/y 均值；空子集回 (0,0)，供叠加层画参照点。 */
    fun centroid(points: List<BlankPoint>): Pair<Double, Double> {
        val finite = points.filter { it.x.isFinite() && it.y.isFinite() }
        if (finite.isEmpty()) {
            return 0.0 to 0.0
        }
        val cx = finite.map { it.x }.average()
        val cy = finite.map { it.y }.average()
        return cx to cy
    }

    /** 帧一句话描述：类别标签加点数与邻近距离，供日志与质检表落文字。 */
    fun describe(frame: BlankFrame): String =
        "${BlankLabel.of(frame.status)} 点数${frame.pointCount} 邻距${String.format("%.2f", frame.neighborDistance)}"

    /** 是否为退化空态：空/单只/静止/全 NaN 都属退化，不参与疏密统计。 */
    fun isDegenerate(frame: BlankFrame): Boolean =
        frame.status == BlankStatus.EMPTY || frame.status == BlankStatus.SINGLE ||
            frame.status == BlankStatus.STILL || frame.status == BlankStatus.ALL_NAN

    /** 坐标非有限点计数：供判断坏点占比，决定是否整帧重采。 */
    fun nonFiniteCount(points: List<BlankPoint>): Int =
        points.count { !it.x.isFinite() || !it.y.isFinite() }

    /** 坐标包围盒：有限点的 x/y 上下界；空子集回零矩形，不返回 null。 */
    fun boundingBox(points: List<BlankPoint>): BoundingBox {
        val finite = points.filter { it.x.isFinite() && it.y.isFinite() }
        if (finite.isEmpty()) {
            return BoundingBox(0.0, 0.0, 0.0, 0.0)
        }
        return BoundingBox(
            finite.minOf { it.x },
            finite.maxOf { it.x },
            finite.minOf { it.y },
            finite.maxOf { it.y }
        )
    }

    /** 离群半径：有限点到重心的最远距离；空子集回 0，供判断是否偏出画面。 */
    fun spreadRadius(points: List<BlankPoint>): Double {
        val finite = points.filter { it.x.isFinite() && it.y.isFinite() }
        if (finite.isEmpty()) {
            return 0.0
        }
        val (cx, cy) = centroid(points)
        val center = BlankPoint(cx, cy)
        return finite.maxOf { distance(it, center) }
    }

    /** 是否含任一非有限点：供采集层快速判断坏点，不必先进入距离计算。 */
    fun hasAnyNonFinite(points: List<BlankPoint>): Boolean = nonFiniteCount(points) > 0

    /** 帧内点数只读封装：有限点数与 handle 口径一致，上层不必再自行过滤。 */
    fun pointCount(points: List<BlankPoint>): Int = finiteCount(points)
}
