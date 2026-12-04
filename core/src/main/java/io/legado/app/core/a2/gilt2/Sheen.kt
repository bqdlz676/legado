package io.legado.app.core.a2.gilt2

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.toRadians

/**
 * 金面高光扫过回执。
 *
 * @param intensity 高光强度 0..1；半角余弦为负时取 0
 * @param halfAngleDeg 观察方向与光源方向夹角的一半，单位度
 * @param noSheen true＝半角余弦为负，金面处于背光侧，不扫出高光
 * @param wrapped true＝原始角度越界，已归一到 0..360
 */
data class SheenResult(
    val intensity: Double,
    val halfAngleDeg: Double,
    val noSheen: Boolean,
    val wrapped: Boolean,
)

/**
 * 金面高光：按观察角与光源角求镜面高光。
 *
 * 为什么背面无高光要单独打标：高光为负的支路不是「高光很弱」，而是视角与光源分居
 * 金面两侧，镜面反射根本回不到观察侧；标 noSheen 让上层区分暗面与弱高光两种观感。
 */
object Sheen {

    /**
     * 求一次扫光强度。角度越界先归一 0..360 标 wrapped；半角余弦为负标 noSheen 取 0。
     */
    fun sweep(observerDeg: Double, lightDeg: Double): SheenResult {
        val observerWrapped = observerDeg < 0.0 || observerDeg >= 360.0
        val lightWrapped = lightDeg < 0.0 || lightDeg >= 360.0
        val observer = wrap(observerDeg)
        val light = wrap(lightDeg)
        val wrapped = observerWrapped || lightWrapped

        val halfAngle = abs(observer - light) / 2.0
        val cosHalf = cos(toRadians(halfAngle))
        if (cosHalf < 0.0) {
            return SheenResult(intensity = 0.0, halfAngleDeg = halfAngle, noSheen = true, wrapped = wrapped)
        }
        return SheenResult(intensity = cosHalf, halfAngleDeg = halfAngle, noSheen = false, wrapped = wrapped)
    }

    /** 角度归一到 0..360；负角与超周角都折回圆周内。 */
    private fun wrap(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0
}
