package io.legado.app.core.text.layout.globe

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.toDegrees
import kotlin.math.toRadians

/**
 * 两点大圆几何结论。
 *
 * @property distanceKm 球面距离（km，地球半径 6371 km）；同点为 0，对径接近 π×R。
 * @property midpoint 两点矢量平均后归一的中点；对径时平均向量抵消，返零向量。
 * @property bearingDeg 初始方位角（0..360，顺时针自北向）；同点 / 对径时无意义，返 0。
 * @property flags 口径标记：[GlobeFlag.SAME_POINT] / [GlobeFlag.ANTIPODAL] / [GlobeFlag.INVALID]。
 */
data class GreatCircleResult(
    val distanceKm: Double,
    val midpoint: Vec3,
    val bearingDeg: Double,
    val flags: Set<GlobeFlag>,
)

/**
 * 大圆运算：球面距离（haversine）、中点、初始方位角。
 *
 * 口径：地球半径固定 6371 km；同点与对径点单列标记，方位角不强行取数。
 */
object GreatCircle {

    const val EARTH_RADIUS_KM: Double = 6371.0

    /** 向量点积阈值：大于 1 − eps 判同点；小于 −1 + eps 判对径。 */
    private const val DOT_EPS: Double = 1e-9

    fun between(a: SpherePoint, b: SpherePoint): GreatCircleResult {
        if (!a.isValid || !b.isValid) {
            return GreatCircleResult(0.0, Vec3.ZERO, 0.0, setOf(GlobeFlag.INVALID))
        }

        val flags = mutableSetOf<GlobeFlag>()
        val dot = a.vec.dot(b.vec)

        if (dot > 1.0 - DOT_EPS) {
            flags += GlobeFlag.SAME_POINT
            return GreatCircleResult(0.0, a.vec, 0.0, flags)
        }

        val antipodal = dot < -1.0 + DOT_EPS
        if (antipodal) flags += GlobeFlag.ANTIPODAL

        val phi1 = a.latDeg.toRadians()
        val phi2 = b.latDeg.toRadians()
        val dPhi = (b.latDeg - a.latDeg).toRadians()
        val dLambda = (b.lonDeg - a.lonDeg).toRadians()

        val halfPhi = sin(dPhi / 2.0)
        val halfLambda = sin(dLambda / 2.0)
        val h = halfPhi * halfPhi +
            cos(phi1) * cos(phi2) * halfLambda * halfLambda
        val angular = 2.0 * atan2(sqrt(h), sqrt(1.0 - h))
        val distance = EARTH_RADIUS_KM * angular

        // 对径时矢量和抵消为零向量；其余情形取归一化平均。
        val midpoint = if (antipodal) {
            Vec3.ZERO
        } else {
            Vec3(a.x + b.x, a.y + b.y, a.z + b.z).normalized()
        }

        // 对径时大圆周不唯一，方位角随取哪条大圆跳变，故不取数。
        val bearing = if (antipodal) {
            0.0
        } else {
            val y = sin(dLambda) * cos(phi2)
            val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
            ((atan2(y, x).toDegrees() % 360.0) + 360.0) % 360.0
        }

        return GreatCircleResult(distance, midpoint, bearing, flags)
    }
}
