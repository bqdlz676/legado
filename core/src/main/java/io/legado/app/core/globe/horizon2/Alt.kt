package io.legado.app.core.globe.horizon2

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.toDegrees
import kotlin.math.toRadians

/**
 * 地平坐标高度角（仰角，度）：sin h = sin φ·sin δ + cos φ·cos δ·cos H。
 *
 * 口径与兜底理由：
 * - 输入均为度；内部转弧度，结果钳回 [-90,90]。
 * - NaN/±Inf 返 0.0（地平口径），不抛异常；asin 输入因浮点略超界先钳到 [-1,1]。
 * - 本件只依赖 kotlin.math，不引用 horizon2 其他类型。
 */
object Alt {

    /**
     * 计算高度角。
     *
     * @param lat 观测地纬度（度）
     * @param decl 太阳赤纬（度）
     * @param hourAngle 时角（度）
     */
    fun altitude(lat: Double, decl: Double, hourAngle: Double): Double {
        if (lat.isNaN() || decl.isNaN() || hourAngle.isNaN() ||
            lat.isInfinite() || decl.isInfinite() || hourAngle.isInfinite()
        ) {
            return 0.0
        }
        val phi = lat.toRadians()
        val delta = decl.toRadians()
        val hRad = hourAngle.toRadians()
        val sinH = sin(phi) * sin(delta) + cos(phi) * cos(delta) * cos(hRad)
        val clamped = when {
            sinH > 1.0 -> 1.0
            sinH < -1.0 -> -1.0
            else -> sinH
        }
        return asin(clamped).toDegrees()
    }
}
