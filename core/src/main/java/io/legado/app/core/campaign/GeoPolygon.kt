package io.legado.app.core.campaign

import kotlin.math.abs
import kotlin.math.sin

/**
 * FU-246 根据地多边形与面积（Compute，纯 JVM，确定性，零平台依赖；不读盘、不联网、不取时钟随机）。
 *
 * 〔干什么〕对一组经纬度点做三件纯几何事：Andrew monotone chain 凸包（去重、去共线）、
 * 球面近似面积（km²）、射线法「点是否在多边形内」。供根据地 / 长征段 / 疆域层消费；
 * 渲染归宿主层，本件不出 Canvas、不持有视图状态。
 *
 * 〔坐标口径〕[LatLng] 为 WGS84 经纬度十进制度：lat ∈ [-90, 90]，lon ∈ [-180, 180]；
 * 越界值由供给方先校验，本件不做投影纠偏。
 *
 * 〔面积公式与单位〕地球按平均半径球面近似（未做椭球修正）：
 *   A = R²/2 · | Σᵢ (λ_{i+1} − λ_{i−1}) · sin φᵢ |
 * 其中 R = [EARTH_RADIUS_KM] km，φ / λ 为弧度制纬度 / 经度；输出单位 km²。
 *
 * 〔跨 180° 经线口径：不支持〕本件不做 ±180° 经线断裂拆分，也不做最近经线归一；
 * 多边形跨越日期变更线时面积与命中结果可能失真，调用方须先在供给侧把经度归一到
 * 同一侧经线带内。环极多边形不做极点修正；点数 < 3 时面积记 0。
 *
 * 〔边界点口径〕[contains] 把落在边或顶点上的点判为 true（闭区间口径）；需要开区间
 * 判定的调用方应自行先做落边排除。
 */

/** 经纬度点：纬度 lat、经度 lon，单位十进制度。 */
data class LatLng(
    val lat: Double,
    val lon: Double,
)

/** 根据地多边形几何内核：凸包 / 面积 / 命中判定全为纯函数，无全局可变状态。 */
object GeoPolygon {

    /** 地球平均半径（km）：WGS84 平均半径，面积公式唯一常量来源。 */
    const val EARTH_RADIUS_KM: Double = 6371.0088

    /** 边界判定容差（度）：叉积与包围盒比较用；小于此偏差视为共线 / 落边。 */
    private const val BOUNDARY_EPS = 1e-9

    /**
     * Andrew monotone chain 凸包：返回逆时针排列的包络顶点（不重复闭合首点）。
     *
     * 〔边界〕空集 → 空表；单点 → 该点；两点 → 两点去重；共线序列只保留两端极值点；
     * 重复点先去重。
     */
    fun convexHull(points: List<LatLng>): List<LatLng> {
        val sorted = points.distinct().sortedWith(compareBy({ it.lat }, { it.lon }))
        if (sorted.size <= 2) return sorted

        val lower = ArrayList<LatLng>()
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower.last(), p) <= 0.0) {
                lower.removeAt(lower.size - 1)
            }
            lower.add(p)
        }

        val upper = ArrayList<LatLng>()
        for (p in sorted.reversed()) {
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper.last(), p) <= 0.0) {
                upper.removeAt(upper.size - 1)
            }
            upper.add(p)
        }

        // 下包 / 上包各去尾一次，避免最右、最左端点重复。
        lower.removeAt(lower.size - 1)
        upper.removeAt(upper.size - 1)
        return lower + upper
    }

    /**
     * 球面近似面积（km²）：先取凸包再套球面多边形公式；凸包顶点 < 3 记 0。
     * 公式、半径与跨经线边界见文件头 KDoc。
     */
    fun sphericalAreaKm2(polygon: List<LatLng>): Double {
        val hull = convexHull(polygon)
        if (hull.size < 3) return 0.0

        var sum = 0.0
        val n = hull.size
        for (i in 0 until n) {
            val prev = hull[(i - 1 + n) % n]
            val next = hull[(i + 1) % n]
            val lonDiffRad = Math.toRadians(next.lon - prev.lon)
            sum += lonDiffRad * sin(Math.toRadians(hull[i].lat))
        }
        return abs(0.5 * EARTH_RADIUS_KM * EARTH_RADIUS_KM * sum)
    }

    /**
     * 射线法命中判定：点在多边形内返 true；落在边 / 顶点上返 true（闭边界口径）。
     * 空多边形恒 false；退化两点形只判落边，不做射线穿越。
     */
    fun contains(polygon: List<LatLng>, p: LatLng): Boolean {
        if (polygon.isEmpty()) return false
        if (isOnBoundary(p, polygon)) return true

        val n = polygon.size
        if (n < 3) return false

        var inside = false
        var j = n - 1
        for (i in 0 until n) {
            val a = polygon[i]
            val b = polygon[j]
            val crossesLat = (a.lat > p.lat) != (b.lat > p.lat)
            if (crossesLat) {
                val lonAtRay = (b.lon - a.lon) * (p.lat - a.lat) / (b.lat - a.lat) + a.lon
                if (p.lon < lonAtRay) inside = !inside
            }
            j = i
        }
        return inside
    }

    /** 边界判定：点落在任一顶点或边上返 true；空多边形返 false。 */
    fun isOnBoundary(p: LatLng, polygon: List<LatLng>): Boolean {
        if (polygon.isEmpty()) return false
        val n = polygon.size
        for (i in 0 until n) {
            if (onSegment(p, polygon[i], polygon[(i + 1) % n])) return true
        }
        return false
    }

    /** 叉积 (a→b) × (a→p)：>0 左偏、<0 右偏、=0 共线；凸包转向判定专用。 */
    private fun cross(o: LatLng, a: LatLng, b: LatLng): Double =
        (a.lat - o.lat) * (b.lon - o.lon) - (a.lon - o.lon) * (b.lat - o.lat)

    /** 落边判定：叉积近 0 且点在 a / b 包围盒内（含容差）。 */
    private fun onSegment(p: LatLng, a: LatLng, b: LatLng): Boolean {
        val cross = (p.lat - a.lat) * (b.lon - a.lon) - (p.lon - a.lon) * (b.lat - a.lat)
        if (abs(cross) > BOUNDARY_EPS) return false
        return p.lat >= minOf(a.lat, b.lat) - BOUNDARY_EPS &&
            p.lat <= maxOf(a.lat, b.lat) + BOUNDARY_EPS &&
            p.lon >= minOf(a.lon, b.lon) - BOUNDARY_EPS &&
            p.lon <= maxOf(a.lon, b.lon) + BOUNDARY_EPS
    }
}
