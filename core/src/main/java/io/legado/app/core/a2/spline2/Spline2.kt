package io.legado.app.core.a2.spline2

import kotlin.math.hypot

/**
 * 平滑离散纯计算内核：Catmull-Rom 取点、参数等距 / 弧长等距重采样、端点幽灵点钳制。
 *
 * 纯计算：无 IO、无线程、无可变全局；入参只读，回执为不可变 data class。
 * CR 基函数取标准均匀参数形式：P(u)=½·[2P1+(−P0+P2)u+(2P0−5P1+4P2−P3)u²+(−P0+3P1−3P2+P3)u³]；
 * 首段幽灵点 P0=P1，末段幽灵点 P3=P2，保证端点不被外侧不存在结点牵拉。
 */
object Spline2 {

    /** 入参合法性收口：空 INVALID；单点 ASSUMED；横坐标回退 INVALID；其余 PLAIN。 */
    private fun validate(points: List<SplinePoint2>): Mark2 {
        if (points.isEmpty()) return Mark2.INVALID
        if (points.size == 1) return Mark2.ASSUMED
        for (i in 1 until points.size) {
            if (points[i].x < points[i - 1].x) return Mark2.INVALID
        }
        return Mark2.PLAIN
    }

    /**
     * Catmull-Rom 取点；参数 t ∈ [0, n−1]，整数部分为段号、小数部分为段内 u。
     * 越界参数钳回首尾结点标 CLAMPED；空 / 回退 INVALID；单点 ASSUMED。
     */
    fun sample(points: List<SplinePoint2>, t: Double): SplineSample2 {
        when (validate(points)) {
            Mark2.INVALID -> return SplineSample2(SplinePoint2(Double.NaN, Double.NaN), Mark2.INVALID)
            Mark2.ASSUMED -> return SplineSample2(points[0], Mark2.ASSUMED)
            else -> Unit
        }
        if (t <= 0.0) return SplineSample2(points[0], Mark2.CLAMPED)
        if (t >= points.size - 1) return SplineSample2(points.last(), Mark2.CLAMPED)
        val i = t.toInt().coerceIn(0, points.size - 2)
        val u = t - i
        return SplineSample2(cr(points, i, u), Mark2.PLAIN)
    }

    /** 单段 CR 求值；端点幽灵点按端点自身钳制。 */
    private fun cr(points: List<SplinePoint2>, i: Int, u: Double): SplinePoint2 {
        val n = points.size
        val p0 = points[maxOf(0, i - 1)]
        val p1 = points[i]
        val p2 = points[i + 1]
        val p3 = points[minOf(n - 1, i + 2)]
        val u2 = u * u
        val u3 = u2 * u
        val x = 0.5 * (
            (2 * p1.x) + (-p0.x + p2.x) * u +
                (2 * p0.x - 5 * p1.x + 4 * p2.x - p3.x) * u2 +
                (-p0.x + 3 * p1.x - 3 * p2.x + p3.x) * u3
            )
        val y = 0.5 * (
            (2 * p1.y) + (-p0.y + p2.y) * u +
                (2 * p0.y - 5 * p1.y + 4 * p2.y - p3.y) * u2 +
                (-p0.y + 3 * p1.y - 3 * p2.y + p3.y) * u3
            )
        return SplinePoint2(x, y)
    }

    /** 累计弦长表：首项 0，末项为总弧长。 */
    fun chordLengths(points: List<SplinePoint2>): List<Double> {
        if (points.isEmpty()) return emptyList()
        val out = ArrayList<Double>(points.size)
        out += 0.0
        for (i in 1 until points.size) {
            val dx = points[i].x - points[i - 1].x
            val dy = points[i].y - points[i - 1].y
            out += out[i - 1] + hypot(dx, dy)
        }
        return out
    }

    /** 参数等距重采样：t 在 [0, n−1] 上均分；count≤0 INVALID；count=1 退化为中点 ASSUMED。 */
    fun resampleUniform(points: List<SplinePoint2>, count: Int): Resample2 {
        val v = validate(points)
        if (v == Mark2.INVALID) return Resample2(emptyList(), count, Mark2.INVALID)
        if (count <= 0) return Resample2(emptyList(), count, Mark2.INVALID)
        if (v == Mark2.ASSUMED) return Resample2(listOf(points[0]), 1, Mark2.ASSUMED)
        if (count == 1) {
            val mid = sample(points, (points.size - 1) / 2.0)
            return Resample2(listOf(mid.point), 1, Mark2.ASSUMED)
        }
        val n = points.size
        val out = ArrayList<SplinePoint2>(count)
        var agg: Mark2 = Mark2.PLAIN
        for (k in 0 until count) {
            val t = k * (n - 1) / (count - 1).toDouble()
            val s = sample(points, t)
            out += s.point
            agg = foldMark(agg, s.mark)
        }
        return Resample2(out, count, agg)
    }

    /** 弧长等距重采样：按累计弦长分数定位，段内直线插值。 */
    fun resampleByLength(points: List<SplinePoint2>, count: Int): Resample2 {
        val v = validate(points)
        if (v == Mark2.INVALID) return Resample2(emptyList(), count, Mark2.INVALID)
        if (count <= 0) return Resample2(emptyList(), count, Mark2.INVALID)
        if (v == Mark2.ASSUMED) return Resample2(listOf(points[0]), 1, Mark2.ASSUMED)
        if (count == 1) {
            val mid = sample(points, (points.size - 1) / 2.0)
            return Resample2(listOf(mid.point), 1, Mark2.ASSUMED)
        }
        val lengths = chordLengths(points)
        val total = lengths.last()
        if (total == 0.0) return Resample2(List(count) { points[0] }, count, Mark2.ASSUMED)
        val out = ArrayList<SplinePoint2>(count)
        for (k in 0 until count) {
            val target = total * k / (count - 1)
            val j = segmentIndex(lengths, target)
            val segLen = lengths[j + 1] - lengths[j]
            val frac = if (segLen == 0.0) 0.0 else (target - lengths[j]) / segLen
            val a = points[j]
            val b = points[j + 1]
            out += SplinePoint2(a.x + frac * (b.x - a.x), a.y + frac * (b.y - a.y))
        }
        return Resample2(out, count, Mark2.PLAIN)
    }

    /** 定位目标弧长所在段；target 超末段钳到末段。 */
    private fun segmentIndex(lengths: List<Double>, target: Double): Int {
        for (j in 0 until lengths.size - 1) {
            if (target <= lengths[j + 1]) return j
        }
        return lengths.size - 2
    }

    /** 汇总态收口：非法 > 钳制 > 推定 > PLAIN。 */
    private fun foldMark(a: Mark2, b: Mark2): Mark2 = when {
        a == Mark2.INVALID || b == Mark2.INVALID -> Mark2.INVALID
        a == Mark2.CLAMPED || b == Mark2.CLAMPED -> Mark2.CLAMPED
        a == Mark2.ASSUMED || b == Mark2.ASSUMED -> Mark2.ASSUMED
        else -> Mark2.PLAIN
    }
}
