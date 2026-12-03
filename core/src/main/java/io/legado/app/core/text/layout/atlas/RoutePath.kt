package io.legado.app.core.text.layout.atlas

import kotlin.math.sqrt

/**
 * 一条路线：世界坐标点列（古驿道 / 行军路线折线）。
 *
 * @property points 世界坐标拐点；首尾与拐点原样保留，中间按步长重采样。
 */
data class RoutePath(val points: List<WorldPoint>) {

    /**
     * 折线转屏幕坐标。
     *
     * @param viewport 目标视口；坐标换算与裁剪都以它为准。
     * @param resampleStep 重采样步长（世界像素 / 点）；≤0 回落 [DEFAULT_RESAMPLE_STEP]。
     * @return 屏幕折线与裁剪标记；[RoutePolyline.clipped] 表示有拐点在视口世界矩形之外。
     */
    fun toScreen(viewport: Viewport, resampleStep: Double = DEFAULT_RESAMPLE_STEP): RoutePolyline {
        val step = if (resampleStep > 0.0) resampleStep else DEFAULT_RESAMPLE_STEP
        val rect = viewport.worldRect()
        val clipped = points.any { !rect.contains(it) }

        val sampled = resample(points, step)
        val screen = sampled.map { viewport.worldToScreen(it.x, it.y) }
        return RoutePolyline(points = screen, clipped = clipped, stepUsed = step)
    }

    /** 沿折线等步长插点；段长不超步长时原样保留端点。 */
    private fun resample(input: List<WorldPoint>, step: Double): List<WorldPoint> {
        if (input.size <= 1) return input
        val out = mutableListOf<WorldPoint>()
        for (i in 0 until input.size - 1) {
            val a = input[i]
            val b = input[i + 1]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val dist = sqrt(dx * dx + dy * dy)
            if (dist <= step || dist <= 0.0) {
                out += a
                continue
            }
            val segments = (dist / step).toInt().coerceAtLeast(1)
            for (k in 0 until segments) {
                val t = k.toDouble() / segments
                out += WorldPoint(a.x + dx * t, a.y + dy * t)
            }
        }
        out += input.last()
        return out
    }

    companion object {
        /** 默认重采样步长：世界像素 / 点；步长越大折线拐点越粗。 */
        const val DEFAULT_RESAMPLE_STEP: Double = 32.0
    }
}

/**
 * 屏幕折线结果。
 *
 * @property points 屏幕坐标点列。
 * @property clipped 有拐点落在视口世界矩形之外（路线被视口裁断）。
 * @property stepUsed 实际生效的重采样步长；注入非法值时已回落默认。
 */
data class RoutePolyline(
    val points: List<ScreenPoint>,
    val clipped: Boolean,
    val stepUsed: Double,
)
