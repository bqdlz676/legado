package io.legado.app.core.a2.hillshade2

import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.toRadians

/**
 * 一格坡面光照的只读结果。
 *
 * @param brightness 亮度，归一到 0..1；背光取最低亮度 0
 * @param backlit 入射角超过 90°（坡面背对光源）时为 true
 * @param wrapped 光源方位角越出 0..360、被模 360 归一到时为 true
 */
data class ShadeResult(
    val brightness: Double,
    val backlit: Boolean,
    val wrapped: Boolean,
) {

    companion object {
        /** 空兜底：亮度取最低 0，避免下游对 null 结果拆字段。 */
        val Empty: ShadeResult = ShadeResult(brightness = 0.0, backlit = true, wrapped = false)
    }
}

/**
 * 坡面光照器：按光源方位角与高度角算坡面明暗。
 *
 * 为什么背光直接压到最低亮度：入射角超过 90° 时坡面实际接不到直射光，
 * 残留正亮度会让背光面看起来像被打了补光，立体关系发飘；取 0 保留轮廓阴影。
 * 方位角按圆周归一：越界不报错，模回 0..360 并标 wrapped，交上层复核输入口径。
 */
object Shade {

    /**
     * 计算一格亮度。
     *
     * @param gradient 坡度梯度模长，来自 [Slope]
     * @param aspectDeg 坡向方位角（度）
     * @param azimuthDeg 光源方位角（度），越界归一到 0..360
     * @param altitudeDeg 光源高度角（度），0 为地平线、90 为天顶
     */
    fun shade(
        gradient: Double,
        aspectDeg: Double,
        azimuthDeg: Double,
        altitudeDeg: Double,
    ): ShadeResult {
        if (!gradient.isFinite() || !aspectDeg.isFinite() ||
            !azimuthDeg.isFinite() || !altitudeDeg.isFinite()
        ) {
            return ShadeResult.Empty
        }

        val wrapped = azimuthDeg < 0.0 || azimuthDeg >= 360.0
        val lightAzimuth = wrap360(azimuthDeg)

        val slopeAngle = atan(gradient)
        val lightAlt = altitudeDeg.toRadians()
        val aspect = aspectDeg.toRadians()
        val azimuth = lightAzimuth.toRadians()

        val diffuse = sin(lightAlt) * cos(slopeAngle) +
            cos(lightAlt) * sin(slopeAngle) * cos(azimuth - aspect)

        if (diffuse < 0.0) {
            // 入射角超过 90°：背光，亮度压到最低。
            return ShadeResult(brightness = 0.0, backlit = true, wrapped = wrapped)
        }
        val brightness = diffuse.coerceIn(0.0, 1.0)
        return ShadeResult(brightness = brightness, backlit = false, wrapped = wrapped)
    }

    private fun wrap360(angle: Double): Double {
        var wrapped = angle % 360.0
        if (wrapped < 0.0) wrapped += 360.0
        return wrapped
    }
}
