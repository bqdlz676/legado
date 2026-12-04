package io.legado.app.core.globe.horizon2

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.toDegrees
import kotlin.math.toRadians

/**
 * 地平坐标方位角（度，从正北顺时针归一到 [0,360)）。
 *
 * 口径与兜底理由：
 * - 公式：东分量 E = −sin H·cos δ；北分量 N = cos φ·sin δ − sin φ·cos δ·cos H；
 *   A = atan2(E, N)，正北为 0、正东为 90。
 * - atan2 主值落在 (-180,180]，统一折到 [0,360)；方位与高度角解耦，不随仰角退化。
 * - NaN/±Inf 返 0.0（正北口径），不抛异常。
 * - 本件只依赖 kotlin.math，不引用 horizon2 其他类型。
 */
object Azim {

    /** 整周（度）。 */
    const val CYCLE: Double = 360.0

    /**
     * 计算方位角。
     *
     * @param lat 观测地纬度（度）
     * @param decl 太阳赤纬（度）
     * @param hourAngle 时角（度）
     */
    fun azimuth(lat: Double, decl: Double, hourAngle: Double): Double {
        if (lat.isNaN() || decl.isNaN() || hourAngle.isNaN() ||
            lat.isInfinite() || decl.isInfinite() || hourAngle.isInfinite()
        ) {
            return 0.0
        }
        val phi = lat.toRadians()
        val delta = decl.toRadians()
        val hRad = hourAngle.toRadians()
        val east = -sin(hRad) * cos(delta)
        val north = cos(phi) * sin(delta) - sin(phi) * cos(delta) * cos(hRad)
        val deg = atan2(east, north).toDegrees()
        return ((deg % CYCLE) + CYCLE) % CYCLE
    }
}
