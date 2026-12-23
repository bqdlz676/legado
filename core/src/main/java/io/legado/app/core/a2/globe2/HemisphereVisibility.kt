package io.legado.app.core.a2.globe2

import kotlin.math.cos
import kotlin.math.sin

/**
 * 半球可见性判定结论。
 */
enum class FaceVerdict {
    /** 目标点在视点所在半球内（点积为正）。 */
    VISIBLE,

    /** 目标点在对侧半球（点积为负）。 */
    HIDDEN,

    /** 落在半球边界附近（点积绝对值在容差内）。 */
    EDGE,
}

/**
 * 半球可见性结果。
 *
 * @param verdict 可见性结论
 * @param dot 视点与目标单位向量点积；非法输入兜底 0
 * @param state 三态标记
 */
data class HemisphereResult(val verdict: FaceVerdict, val dot: Double, val state: GeoState)

/**
 * 半球 / 视向可见性判定器：把经纬度换算成单位向量，按点积判目标是否在视点半球。
 *
 * 为什么用单位向量点积而不是大圆距离：半球边界是过球心的平面，点积符号直接对应两侧；
 * 大圆距离要走反余弦，多一次反三角，且对边界相切不如点积直观。本件只做角度到向量的
 * 纯算术推导，不持有地球半径，也不绑定任何相机投影对象。
 */
object HemisphereVisibility {

    /** 边界相切容差：点积落在此区间内记 EDGE。 */
    private const val EDGE_EPSILON: Double = 1e-9

    /** 经纬度转单位向量；输入非数值返回 null，交由上层走 Invalid 兜底。 */
    private fun unitVector(latDeg: Double, lonDeg: Double): Triple<Double, Double, Double>? {
        if (latDeg.isNaN() || lonDeg.isNaN()) {
            return null
        }
        val lat = Math.toRadians(latDeg)
        val lon = Math.toRadians(lonDeg)
        val cosLat = cos(lat)
        return Triple(cosLat * cos(lon), cosLat * sin(lon), sin(lat))
    }

    /**
     * 判目标 ([targetLat],[targetLon]) 是否在视点 ([eyeLat],[eyeLon]) 所在半球。
     *
     * 任一角度非数值判 Invalid，点积兜底 0、结论 HIDDEN；点积落在容差内记 EDGE。
     */
    fun test(
        eyeLat: Double,
        eyeLon: Double,
        targetLat: Double,
        targetLon: Double,
    ): HemisphereResult {
        val eye = unitVector(eyeLat, eyeLon)
        val target = unitVector(targetLat, targetLon)
        if (eye == null || target == null) {
            return HemisphereResult(FaceVerdict.HIDDEN, 0.0, GeoState.Invalid)
        }
        val dot = eye.first * target.first + eye.second * target.second + eye.third * target.third
        val verdict = when {
            dot > EDGE_EPSILON -> FaceVerdict.VISIBLE
            dot < -EDGE_EPSILON -> FaceVerdict.HIDDEN
            else -> FaceVerdict.EDGE
        }
        return HemisphereResult(verdict, dot, GeoState.Assumed)
    }

    /**
     * 第二支路：带方向张角的视锥可见性近似——目标相对视点的大圆夹角小于
     * [halfAngleDeg] 记 VISIBLE，落在张角边界记 EDGE，超出记 HIDDEN。
     *
     * 张角非正、不小于 180 度或非数值判 Invalid，结论兜底 HIDDEN；张角合法时复用
     * 半球点积结果，按张角余弦阈值二次归类。
     */
    fun inCone(
        eyeLat: Double,
        eyeLon: Double,
        targetLat: Double,
        targetLon: Double,
        halfAngleDeg: Double,
    ): HemisphereResult {
        if (halfAngleDeg.isNaN() || halfAngleDeg <= 0.0 || halfAngleDeg >= 180.0) {
            return HemisphereResult(FaceVerdict.HIDDEN, 0.0, GeoState.Invalid)
        }
        val base = test(eyeLat, eyeLon, targetLat, targetLon)
        if (base.state == GeoState.Invalid) {
            return base
        }
        val cosHalf = cos(Math.toRadians(halfAngleDeg))
        val dot = base.dot
        val verdict = when {
            dot >= cosHalf - EDGE_EPSILON -> FaceVerdict.VISIBLE
            dot > -EDGE_EPSILON -> FaceVerdict.EDGE
            else -> FaceVerdict.HIDDEN
        }
        return HemisphereResult(verdict, dot, base.state)
    }
}
