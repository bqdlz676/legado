package io.legado.app.core.campaign.supply2

import kotlin.math.sqrt

/**
 * 粮道路线里程结果快照。
 *
 * @param length 折线累计里程（欧氏距离逐段求和）；invalid 时为 0
 * @param invalid 点列非法标记：空点列或不足两点
 */
data class RouteTrace(
    val length: Double,
    val invalid: Boolean,
)

/**
 * 粮道折线里程器：逐段累加相邻营站点的欧氏距离。
 *
 * 口径与兜底：
 * - 空点列判 invalid；只有一个站点时折线无段可走，同样判 invalid 返 0。
 * - 坐标按平面欧氏距离累计，不做大地测量投影；量纲由调用方保证。
 */
object Route {

    /**
     * 计算折线里程。
     *
     * @param points 站点坐标表，每项为 (x, y)
     */
    fun measure(points: List<Pair<Double, Double>>): RouteTrace {
        if (points.size < 2) return RouteTrace(0.0, invalid = true)
        var total = 0.0
        for (i in 1 until points.size) {
            val dx = points[i].first - points[i - 1].first
            val dy = points[i].second - points[i - 1].second
            total += sqrt(dx * dx + dy * dy)
        }
        return RouteTrace(total, invalid = false)
    }
}
