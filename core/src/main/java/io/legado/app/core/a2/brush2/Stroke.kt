package io.legado.app.core.a2.brush2

/** 轨迹上的一个采样点。 */
data class StrokePoint(val x: Double, val y: Double)

/**
 * 平滑回执。
 *
 * @param anchors 二次贝塞尔锚点（相邻留存采样的中点）；不可成线时为空
 * @param controls 二次贝塞尔控制点（留存采样的内插点）
 * @param degenerate 相邻重合点被跳过的个数
 * @param invalid true＝去重后可用点少于 2，构不成一条轨迹
 * @param segments 可成段的二次贝塞尔段数
 */
data class SmoothResult(
    val anchors: List<StrokePoint>,
    val controls: List<StrokePoint>,
    val degenerate: Int,
    val invalid: Boolean,
    val segments: Int,
)

/**
 * 运笔轨迹平滑：二次贝塞尔串联控制点。
 *
 * 为什么用中点锚 + 原内插点作控制：相邻采样点直接连线会在手抖处出尖角；取相邻中点
 * 为锚、原内插点为控制，曲线自然贴着原轨迹走，又把折角磨成弧，且不改动原始采样。
 */
object Stroke {

    /** 重合判据：距离平方小于此值视为同一点，避免浮点抖动误判成两个点。 */
    private const val EPSILON_SQ = 1e-18

    /**
     * 平滑一条采样轨迹。相邻重合点标 degenerate 跳过；留存点少于 2 判 invalid。
     */
    fun smooth(raw: List<StrokePoint>): SmoothResult {
        if (raw.size < 2) {
            return SmoothResult(emptyList(), emptyList(), degenerate = 0, invalid = true, segments = 0)
        }

        var degenerate = 0
        val kept = ArrayList<StrokePoint>()
        for (point in raw) {
            val last = kept.lastOrNull()
            if (last != null && coincide(last, point)) {
                degenerate++
                continue
            }
            kept.add(point)
        }

        if (kept.size < 2) {
            return SmoothResult(emptyList(), emptyList(), degenerate, invalid = true, segments = 0)
        }

        val controls = kept.drop(1).dropLast(1)
        val anchors = List(kept.size - 1) { i -> midpoint(kept[i], kept[i + 1]) }
        val segments = maxOf(0, anchors.size - 1)
        return SmoothResult(anchors, controls, degenerate, invalid = false, segments)
    }

    /** 二次贝塞尔求值：锚 a、控制 c、锚 b，参数 t∈0..1；t=0 归 a，t=1 归 b。 */
    fun quadratic(a: StrokePoint, control: StrokePoint, b: StrokePoint, t: Double): StrokePoint {
        val u = 1.0 - t
        val x = u * u * a.x + 2 * u * t * control.x + t * t * b.x
        val y = u * u * a.y + 2 * u * t * control.y + t * t * b.y
        return StrokePoint(x, y)
    }

    private fun coincide(a: StrokePoint, b: StrokePoint): Boolean {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return dx * dx + dy * dy <= EPSILON_SQ
    }

    private fun midpoint(a: StrokePoint, b: StrokePoint) =
        StrokePoint((a.x + b.x) / 2.0, (a.y + b.y) / 2.0)
}
