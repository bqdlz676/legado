package io.legado.app.core.text.layout.globe

import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sin
import kotlin.math.toDegrees

/**
 * 大圆折线插值结果。
 *
 * @property points 沿大圆周均匀采样的点列，含两端；长度为 [effectiveSegments] + 1。
 * @property effectiveSegments 归一化后的实际段数。
 * @property flags 口径标记：[GlobeFlag.SPLIT_AT_DATE_LINE] / [GlobeFlag.ASSUMED] /
 * [GlobeFlag.CLAMPED] / [GlobeFlag.INVALID]。
 */
data class PathResult(
    val points: List<SpherePoint>,
    val effectiveSegments: Int,
    val flags: Set<GlobeFlag>,
)

/**
 * 大圆折线：按段数等分做球面线性插值（slerp）。
 *
 * 边界口径：段数 <2 回落 2 并标 [GlobeFlag.ASSUMED]；>720 钳 720 并标 [GlobeFlag.CLAMPED]
 * （再多段数没有视觉收益，只烧算力）；相邻经度差 >180° 标 [GlobeFlag.SPLIT_AT_DATE_LINE]，
 * 渲染侧必须拆两段，否则折线会横穿整张地图画一条假线。
 */
object Path {

    const val MIN_SEGMENTS: Int = 2
    const val MAX_SEGMENTS: Int = 720

    private const val SLERP_EPS: Double = 1e-12

    fun greatCircle(a: SpherePoint, b: SpherePoint, segments: Int): PathResult {
        if (!a.isValid || !b.isValid) {
            return PathResult(listOf(a, b), 0, setOf(GlobeFlag.INVALID))
        }

        val flags = mutableSetOf<GlobeFlag>()

        var segs = segments
        if (segs < MIN_SEGMENTS) {
            segs = MIN_SEGMENTS
            flags += GlobeFlag.ASSUMED
        }
        if (segs > MAX_SEGMENTS) {
            segs = MAX_SEGMENTS
            flags += GlobeFlag.CLAMPED
        }

        // 原始经度差超过半圈，说明连线在平面投影上跨过了日期变更线。
        if (kotlin.math.abs(b.lonDeg - a.lonDeg) > 180.0) {
            flags += GlobeFlag.SPLIT_AT_DATE_LINE
        }

        val dot = a.vec.dot(b.vec).coerceIn(-1.0, 1.0)
        val omega = acos(dot)
        val sinOmega = sin(omega)
        // 退化按点积判：同点 omega≈0；对径 omega≈π，sin 同样趋零但大圆平面不唯一，
        // 不能凭 sinOmega 趋零就当成同点。两类都不做除法，避免权重爆炸出 NaN。
        val samePoint = dot > 1.0 - SLERP_EPS
        val antipodal = dot < -1.0 + SLERP_EPS
        val degenerate = samePoint || antipodal

        val samples = ArrayList<SpherePoint>(segs + 1)
        for (i in 0..segs) {
            val t = i.toDouble() / segs.toDouble()
            val vec = if (degenerate) {
                a.vec
            } else {
                val wA = sin((1.0 - t) * omega) / sinOmega
                val wB = sin(t * omega) / sinOmega
                Vec3(
                    x = wA * a.x + wB * b.x,
                    y = wA * a.y + wB * b.y,
                    z = wA * a.z + wB * b.z,
                ).normalized()
            }
            samples += pointFromVec(vec)
        }

        return PathResult(samples, segs, flags)
    }

    /** 由单位向量反解经纬度；采样点不回带构造口径标记，避免污染统计计数。 */
    private fun pointFromVec(vec: Vec3): SpherePoint {
        val unit = vec.normalized()
        if (unit.isZero) return SpherePoint.INVALID
        val lat = asin(unit.z.coerceIn(-1.0, 1.0)).toDegrees()
        val lon = wrapLon(atan2(unit.y, unit.x).toDegrees())
        return SpherePoint(lat, lon, unit, emptySet())
    }

    private fun wrapLon(lon: Double): Double {
        val shifted = (lon + 180.0) % 360.0
        val wrapped = if (shifted < 0) shifted + 360.0 else shifted
        return wrapped - 180.0
    }
}
