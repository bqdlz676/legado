package io.legado.app.core.text.layout.metal

import kotlin.math.roundToInt

/**
 * 材质阶：一档金属的底色、暗部与反射参数。
 *
 * 〔为什么分底色 / 暗部两色〕金属不是平涂一色：正对取底色，掠射压到暗部，中间按 t
 * 插值；只给一色会让金线缺体积感，远看像平涂塑料。
 * 〔参数口径〕specStrength 镜面强度、edgeBoost 边缘加成均 ∈ [0,1]，越界钳制并标
 * [clamped]；工厂 [create] 统一收口钳制，调用方拿到的阶参数恒在域内。
 * 本件只算阶参数与色阶插值，不持有平台 Color、不做绘制。
 */
data class MetalGrade(
    val name: String,
    val baseArgb: Int,
    val darkArgb: Int,
    val specStrength: Double,
    val edgeBoost: Double,
    val clamped: Boolean,
) {

    /** 底色到暗部按 t 线性插值；t ∈ [0,1]，越界钳 0..1 并标 [GradientSample.clamped]。 */
    fun gradientAt(t: Double): GradientSample {
        var clamped = false
        var tt = t
        if (tt < 0.0) {
            tt = 0.0
            clamped = true
        } else if (tt > 1.0) {
            tt = 1.0
            clamped = true
        }
        return GradientSample(
            argb = interpolateArgb(baseArgb, darkArgb, tt),
            t = tt,
            clamped = clamped,
        )
    }

    companion object {
        /** 工厂：specStrength / edgeBoost 越 [0,1] 钳制，任一被钳标 [MetalGrade.clamped]。 */
        fun create(
            name: String,
            baseArgb: Int,
            darkArgb: Int,
            specStrength: Double,
            edgeBoost: Double,
        ): MetalGrade {
            var clamped = false
            var ss = specStrength
            if (ss < 0.0) {
                ss = 0.0
                clamped = true
            } else if (ss > 1.0) {
                ss = 1.0
                clamped = true
            }
            var eb = edgeBoost
            if (eb < 0.0) {
                eb = 0.0
                clamped = true
            } else if (eb > 1.0) {
                eb = 1.0
                clamped = true
            }
            return MetalGrade(name, baseArgb, darkArgb, ss, eb, clamped)
        }

        private fun channel(argb: Int, shift: Int): Int = (argb ushr shift) and 0xFF

        private fun mixChannel(a: Int, b: Int, t: Double): Int {
            val value = a + (b - a) * t
            return value.roundToInt().coerceIn(0, 255)
        }

        /** 四通道各自线性插值；t=0 回 a，t=1 回 b。 */
        private fun interpolateArgb(a: Int, b: Int, t: Double): Int {
            val alpha = mixChannel(channel(a, 24), channel(b, 24), t)
            val red = mixChannel(channel(a, 16), channel(b, 16), t)
            val green = mixChannel(channel(a, 8), channel(b, 8), t)
            val blue = mixChannel(channel(a, 0), channel(b, 0), t)
            return (alpha shl 24) or (red shl 16) or (green shl 8) or blue
        }
    }
}

/**
 * 一次色阶采样。
 *
 * @property argb 插值后 ARGB，四通道恒在 0..255。
 * @property t 钳后的插值参数，恒在 0..1。
 * @property clamped 输入 t 是否越界被钳制。
 */
data class GradientSample(
    val argb: Int,
    val t: Double,
    val clamped: Boolean,
)
