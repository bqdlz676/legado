package io.legado.app.core.text.layout.warmap

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * 军图平面点（本层几何坐标，不绑屏幕密度、不做变换）。
 */
data class WarPoint(val x: Double, val y: Double)

/**
 * 曲线采样结果。
 *
 * @property points 采样点列，含起终点；抽稀后首尾仍相接。
 * @property rawCount 抽稀前点数；未抽稀时等于 [points.size]。
 * @property clamped 步长上限无效，已钳回默认值。
 * @property thinned 原始点数超上限，已按弧长等距抽稀。
 */
data class CurveSample(
    val points: List<WarPoint>,
    val rawCount: Int,
    val clamped: Boolean,
    val thinned: Boolean,
)

/**
 * 进军曲线采样：二次贝塞尔按曲率自适应细分，弯处点密、直处点疏。
 *
 * 〔弧型口径〕控制点取起终点中点沿弦向法向偏移 [bowPx]；[bowPx] 为 0 时控制点
 * 退化为中点，整条曲线即直线。法向取向固定（弦逆时针转 90°），正负 bowPx 分两侧。
 * 〔步长口径〕相邻弦长不得超过 maxStepPx；局部弧顶到弦的垂距过大即继续细分，
 * 避免直段堆点、弧顶出折角。
 * 〔熔断口径〕细分深度有上限，极端曲率下不再无限下钻，步长保证在常规量程内成立。
 */
object MarchCurve {

    /** 步长上限无效时的默认步长（px）。 */
    const val DEFAULT_MAX_STEP_PX: Double = 8.0

    /** 点数上限默认值。 */
    const val DEFAULT_MAX_POINTS: Int = 256

    /** 细分深度熔断：防止极端曲率下递归失控。 */
    private const val MAX_DEPTH: Int = 24

    /** 垂距相对步长的细分比例：弧鼓出本地弦这么多就再分一刀。 */
    private const val DEV_RATIO: Double = 0.25

    /**
     * 把两点间带弧度的曲线采样成点列。
     *
     * @param bowPx 弧度偏移；0 退化为直线。
     * @param maxStepPx 相邻点弦长上限；≤0 钳到 [DEFAULT_MAX_STEP_PX] 并标 [CurveSample.clamped]。
     * @param maxPoints 点数上限，可注入；超出后等距抽稀并标 [CurveSample.thinned]。
     */
    fun sample(
        fromX: Double,
        fromY: Double,
        toX: Double,
        toY: Double,
        bowPx: Double,
        maxStepPx: Double,
        maxPoints: Int = DEFAULT_MAX_POINTS,
    ): CurveSample {
        val clamped = maxStepPx <= 0.0
        val step = if (clamped) DEFAULT_MAX_STEP_PX else maxStepPx

        val chordLen = hypot(toX - fromX, toY - fromY)
        val nx: Double
        val ny: Double
        if (chordLen < 1e-12) {
            nx = 0.0
            ny = 0.0
        } else {
            // 弦向法向：(dx, dy) 逆时针转 90° 为 (-dy, dx)。
            nx = -(toY - fromY) / chordLen
            ny = (toX - fromX) / chordLen
        }
        val cx = (fromX + toX) / 2.0 + nx * bowPx
        val cy = (fromY + toY) / 2.0 + ny * bowPx

        val out = ArrayList<WarPoint>()
        out.add(WarPoint(fromX, fromY))
        subdivide(
            t1 = 0.0,
            p1 = WarPoint(fromX, fromY),
            t2 = 1.0,
            p2 = WarPoint(toX, toY),
            cx = cx,
            cy = cy,
            ax = fromX,
            ay = fromY,
            bx = toX,
            by = toY,
            step = step,
            depth = 0,
            out = out,
        )

        val cap = if (maxPoints < 2) DEFAULT_MAX_POINTS else maxPoints
        var thinned = false
        var points: List<WarPoint> = out
        if (out.size > cap) {
            points = thinEquidistant(out, cap)
            thinned = true
        }
        return CurveSample(points = points, rawCount = out.size, clamped = clamped, thinned = thinned)
    }

    /** 二次贝塞尔参数点。 */
    private fun bezier(
        t: Double,
        ax: Double,
        ay: Double,
        cx: Double,
        cy: Double,
        bx: Double,
        by: Double,
    ): WarPoint {
        val u = 1.0 - t
        val w0 = u * u
        val w1 = 2.0 * u * t
        val w2 = t * t
        return WarPoint(w0 * ax + w1 * cx + w2 * bx, w0 * ay + w1 * cy + w2 * by)
    }

    /** 自适应细分：弦过长或弧顶鼓出本地弦过多，就中点一刀两断。 */
    private fun subdivide(
        t1: Double,
        p1: WarPoint,
        t2: Double,
        p2: WarPoint,
        cx: Double,
        cy: Double,
        ax: Double,
        ay: Double,
        bx: Double,
        by: Double,
        step: Double,
        depth: Int,
        out: MutableList<WarPoint>,
    ) {
        val tm = (t1 + t2) / 2.0
        val pm = bezier(tm, ax, ay, cx, cy, bx, by)
        val chord = hypot(p2.x - p1.x, p2.y - p1.y)
        val dev = perpendicularDistance(pm, p1, p2)
        val needSplit = depth < MAX_DEPTH && (chord > step || dev > step * DEV_RATIO)
        if (!needSplit) {
            out.add(p2)
            return
        }
        subdivide(t1, p1, tm, pm, cx, cy, ax, ay, bx, by, step, depth + 1, out)
        subdivide(tm, pm, t2, p2, cx, cy, ax, ay, bx, by, step, depth + 1, out)
    }

    /** 点到线段的垂距；线段退化时回退到点到端点距离。 */
    private fun perpendicularDistance(p: WarPoint, a: WarPoint, b: WarPoint): Double {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len2 = dx * dx + dy * dy
        if (len2 < 1e-12) return hypot(p.x - a.x, p.y - a.y)
        return abs(dx * (a.y - p.y) - (a.x - p.x) * dy) / sqrt(len2)
    }

    /** 超上限后按折线弧长等距抽稀，首尾点保留。 */
    private fun thinEquidistant(pts: List<WarPoint>, cap: Int): List<WarPoint> {
        if (pts.size <= 2 || cap <= 2) return pts
        val cum = DoubleArray(pts.size)
        var total = 0.0
        for (i in 1 until pts.size) {
            total += hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
            cum[i] = total
        }
        val result = ArrayList<WarPoint>(cap)
        for (k in 0 until cap) {
            val target = total * k / (cap - 1)
            var i = 1
            while (i < pts.size - 1 && cum[i] < target) i += 1
            val segLen = cum[i] - cum[i - 1]
            val f = if (segLen < 1e-12) 0.0 else (target - cum[i - 1]) / segLen
            val a = pts[i - 1]
            val b = pts[i]
            result.add(WarPoint(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f))
        }
        return result
    }
}
