package io.legado.app.core.geo.place.distance

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 球面距离（Haversine 大圆距离）：输入为钳制后的合法坐标，输出公里值。
 *
 * 为什么用 Haversine：两点经纬度已知时，大圆距离对短途 / 长途都稳定，
 * 不依赖投影坐标系；本层只做纯几何计算，不接地图 SDK。
 *
 * 纯度闸：不读系统钟、不记日志；同输入两次结果逐位一致。
 */
object SphereDistance {

    /** 地球平均半径（公里）；取通行均值 6371 km，精度满足阅读器内估算口径。 */
    const val EARTH_RADIUS_KM: Double = 6371.0

    /**
     * 两点球面距离（公里）。
     *
     * 分支顺序：同点短路 → 角度转弧度 → 纬度差 / 经度差 → Haversine 半正矢 → 反算圆心角。
     * 同点短路是硬口径：spec 要求同点返回 0，避免公式在浮点边界留下微小残差。
     */
    fun haversineKm(a: SphereCoord, b: SphereCoord): Double {
        if (a.latDeg == b.latDeg && a.lngDeg == b.lngDeg) return 0.0

        val phi1 = a.latDeg.toRad()
        val phi2 = b.latDeg.toRad()
        val deltaPhi = (b.latDeg - a.latDeg).toRad()
        val deltaLambda = (b.lngDeg - a.lngDeg).toRad()

        val halfHav = sin(deltaPhi / 2).let { it * it } +
            cos(phi1) * cos(phi2) * sin(deltaLambda / 2).let { it * it }
        val centralAngle = 2 * atan2(sqrt(halfHav), sqrt(1 - halfHav))

        return EARTH_RADIUS_KM * centralAngle
    }

    /** 角度制 → 弧度制；公式内部统一用弧度。 */
    private fun Double.toRad(): Double = this * PI / 180.0
}
