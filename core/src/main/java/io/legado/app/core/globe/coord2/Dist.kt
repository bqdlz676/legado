package io.legado.app.core.globe.coord2

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.toRadians

/**
 * 球面大圆弧距离（haversine）。
 *
 * 口径与兜底理由：
 * - 两点同坐标返 0；距离非负，量纲与传入半径一致（默认地球平均半径 6371.0 km）。
 * - radius ≤ 0 视为半径脏值，回退 6371.0 km，避免负半径把距离算成镜像负值。
 * - 任一坐标为 NaN/±Inf 返 0.0 不抛异常：脏输入不参与链式计算。
 * - 角度内部用弧度；本件只依赖 kotlin.math，不引用 coord2 其他类型。
 */
object Dist {

    /** 默认地球平均半径（km）。 */
    const val DEFAULT_RADIUS_KM: Double = 6371.0

    /**
     * haversine 球面距离。
     *
     * @param lat1 点一纬度（度）
     * @param lng1 点一经度（度）
     * @param lat2 点二纬度（度）
     * @param lng2 点二经度（度）
     * @param radius 球体半径；≤0 回退 [DEFAULT_RADIUS_KM]
     */
    fun haversine(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double,
        radius: Double = DEFAULT_RADIUS_KM,
    ): Double {
        if (lat1.isNaN() || lng1.isNaN() || lat2.isNaN() || lng2.isNaN() ||
            lat1.isInfinite() || lng1.isInfinite() || lat2.isInfinite() || lng2.isInfinite()
        ) {
            return 0.0
        }
        val r = if (radius > 0.0) radius else DEFAULT_RADIUS_KM
        val phi1 = lat1.toRadians()
        val phi2 = lat2.toRadians()
        val dPhi = (lat2 - lat1).toRadians()
        val dLambda = (lng2 - lng1).toRadians()
        val sinHalfPhi = sin(dPhi / 2.0)
        val sinHalfLambda = sin(dLambda / 2.0)
        val h = sinHalfPhi * sinHalfPhi +
            cos(phi1) * cos(phi2) * sinHalfLambda * sinHalfLambda
        val central = 2.0 * atan2(sqrt(h), sqrt(1.0 - h))
        return r * central
    }
}
