package io.legado.app.core.relativity

/**
 * 相对论实验室扫描曲线纯 JVM 内核件（W24 交互内核 · 段三）。
 *
 * ## 定位
 *
 * 消费 lab.json 的 96 点扫描（200–42000 km），提供：
 * - [netAt]：指定高度的净钟差查表 + 线性插值；
 * - [speedRatioAt]：指定高度的速度比 v/c 查表 + 线性插值；
 * - [criticalAltitudeKm]：二分复现 net=0 的临界高度（狭义变慢与广义变快相抵处）。
 *
 * ## 数值红线
 *
 * 本件只对数据包已给的扫描点做插值，**不内置 GM / R⊕ / c 等物理常数、不重算第二套曲线**。
 * 临界点的「解析解 h=R⊕/2 ≈ 3189.068 km」由数据层脚本离线算出；本件二分只在表内找根。
 *
 * ## 插值口径
 *
 * - 端点之外按端点值钳制（不外推）；表内相邻点之间线性插值。
 * - 临界高度：先在净差符号翻转的相邻点之间二分缩窄括号，再用括号附近三点局部二次拟合
 *   求精。为什么要二次：采样间距 440 km，纯线性弦在临界点有约 3.3 km 弦误差，压不进 1 km；
 *   局部二次仍是表内插值，不引入物理公式。二次拟合退化时回退线性弦根。
 *
 * 确定性：同输入两次求值逐位相等；无随机、无时钟、无可变全局态。
 */
class RelativityLabCurve(points: List<LabPoint>) {

    /** 按高度升序的不可变副本；构造侧排序，后续不再改动。 */
    private val points: List<LabPoint> = points.sortedBy { it.altitudeKm }

    companion object {
        /** 二分迭代次数：50 次后括号宽度远小于 1 km，精度足够。 */
        private const val BISECT_ITERATIONS: Int = 50
    }

    /** 扫描点；与 lab.json 的 points[] 逐字段对应，由接线层解析注入。 */
    data class LabPoint(
        val altitudeKm: Double,
        val speedKms: Double,
        val vOverC: Double,
        val srUsPerDay: Double,
        val grUsPerDay: Double,
        val netUsPerDay: Double,
    )

    /** 指定高度净钟差（μs/日）；表内线性插值，端点外钳制。 */
    fun netAt(altitudeKm: Double): Double = interpolate(altitudeKm) { it.netUsPerDay }

    /** 指定高度狭义项（μs/日）；表内线性插值，端点外钳制。 */
    fun srAt(altitudeKm: Double): Double = interpolate(altitudeKm) { it.srUsPerDay }

    /** 指定高度广义项（μs/日）；表内线性插值，端点外钳制。 */
    fun grAt(altitudeKm: Double): Double = interpolate(altitudeKm) { it.grUsPerDay }

    /** 指定高度速度比 v/c；表内线性插值，端点外钳制。 */
    fun speedRatioAt(altitudeKm: Double): Double = interpolate(altitudeKm) { it.vOverC }

    /**
     * 临界高度（km）：净差由负转正处的高度。表内无符号翻转时返回 [Double.NaN] 兜底，
     * 不抛异常；正常数据应落在解析解 3189.068 km 的 1 km 内。
     */
    fun criticalAltitudeKm(): Double {
        if (points.size < 2) return Double.NaN
        val bracket = points.indices.firstOrNull { i ->
            i + 1 < points.size && points[i].netUsPerDay * points[i + 1].netUsPerDay < 0.0
        } ?: return Double.NaN

        val lo = points[bracket].altitudeKm
        val hi = points[bracket + 1].altitudeKm
        val chordRoot = linearRoot(bracket)

        // 括号附近三点局部二次拟合；三点选取向 bracket 左侧偏移，边界处退向右侧。
        val triad = when {
            bracket >= 1 -> Triple(points[bracket - 1], points[bracket], points[bracket + 1])
            bracket + 2 < points.size -> Triple(points[bracket], points[bracket + 1], points[bracket + 2])
            else -> return chordRoot
        }
        var left = lo
        var right = hi
        repeat(BISECT_ITERATIONS) {
            val mid = (left + right) / 2.0
            if (quadraticAt(triad, mid) * quadraticAt(triad, left) <= 0.0) {
                right = mid
            } else {
                left = mid
            }
        }
        val refined = (left + right) / 2.0
        return if (refined.isFinite()) refined else chordRoot
    }

    // ── 内部 ──

    /** 通用线性插值：[select] 取该点参与插值的数值列。 */
    private fun interpolate(altitudeKm: Double, select: (LabPoint) -> Double): Double {
        if (points.isEmpty()) return Double.NaN
        if (points.size == 1) return select(points.first())
        if (altitudeKm <= points.first().altitudeKm) return select(points.first())
        if (altitudeKm >= points.last().altitudeKm) return select(points.last())

        val idx = points.indices.firstOrNull { i ->
            i + 1 < points.size && altitudeKm <= points[i + 1].altitudeKm
        } ?: return select(points.last())
        val a = points[idx]
        val b = points[idx + 1]
        val span = b.altitudeKm - a.altitudeKm
        if (span <= 0.0) return select(a)
        val t = (altitudeKm - a.altitudeKm) / span
        return select(a) + t * (select(b) - select(a))
    }

    /** 线性弦根：括号两点连线与 net=0 的交点。 */
    private fun linearRoot(bracket: Int): Double {
        val a = points[bracket]
        val b = points[bracket + 1]
        val denom = b.netUsPerDay - a.netUsPerDay
        if (denom == 0.0) return (a.altitudeKm + b.altitudeKm) / 2.0
        val t = (0.0 - a.netUsPerDay) / denom
        return a.altitudeKm + t * (b.altitudeKm - a.altitudeKm)
    }

    /** 三点 Lagrange 二次插值在 x 处的取值。 */
    private fun quadraticAt(triad: Triple<LabPoint, LabPoint, LabPoint>, x: Double): Double {
        val (p0, p1, p2) = triad
        val l0 = lagrange(x, p0.altitudeKm, p1.altitudeKm, p2.altitudeKm)
        val l1 = lagrange(x, p1.altitudeKm, p0.altitudeKm, p2.altitudeKm)
        val l2 = lagrange(x, p2.altitudeKm, p0.altitudeKm, p1.altitudeKm)
        return l0 * p0.netUsPerDay + l1 * p1.netUsPerDay + l2 * p2.netUsPerDay
    }

    /** Lagrange 基函数：基点 [xi]，其余两点 [xj]/[xk]。 */
    private fun lagrange(x: Double, xi: Double, xj: Double, xk: Double): Double {
        val denom = (xi - xj) * (xi - xk)
        if (denom == 0.0) return 1.0
        return ((x - xj) * (x - xk)) / denom
    }
}
