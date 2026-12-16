package io.legado.app.core.text.layout.metal

import kotlin.math.pow

/**
 * 镜面高光：Blinn-Phong 硬边亮点，金属高光比塑料窄而锐，靠 shininess 收紧锥角。
 *
 * 〔口径〕intensity = strength · max(0, N·H)^shininess；N·H 为法线与半程向量点积，
 * 越负越背离光源，按 0 处理；shininess ≤0 退到 1（不锥角也不散光）。
 * 〔钳制口径〕normalDotHalf <0 钳 0 标 [SpecResult.clamped]；shininess ≤0 钳 1 标 clamped；
 * 输出钳到 0..[defaultUpperBound]（上限可注入），越出该区间标 [SpecResult.capped]，
 * 防止高光叠到白成一片。
 * 本件只算高光强度，不混合底色、不绘制。
 */
object Specular {

    /** 默认输出上限：反射带亮度不得越过白场，超出由上层叠色也救不回细节。 */
    const val DEFAULT_UPPER_BOUND: Double = 1.0

    /**
     * 计算一次镜面高光强度。
     *
     * @param normalDotHalf 法线与半程向量点积；<0 按 0 处理。
     * @param shininess 高光锥角锐度；≤0 钳到 1。
     * @param strength 高光强度倍率。
     * @param upperBound 输出上限，默认 [DEFAULT_UPPER_BOUND]。
     */
    fun spec(
        normalDotHalf: Double,
        shininess: Double,
        strength: Double,
        upperBound: Double = DEFAULT_UPPER_BOUND,
    ): SpecResult {
        var clamped = false
        var capped = false

        var ndh = normalDotHalf
        if (ndh < 0.0) {
            ndh = 0.0
            clamped = true
        }

        var sh = shininess
        if (sh <= 0.0) {
            sh = 1.0
            clamped = true
        }

        val bound = if (upperBound < 0.0) DEFAULT_UPPER_BOUND else upperBound
        val raw = if (ndh <= 0.0) 0.0 else strength * ndh.pow(sh)

        var out = raw
        if (out > bound) {
            out = bound
            capped = true
        } else if (out < 0.0) {
            out = 0.0
            capped = true
        }

        return SpecResult(
            intensity = out,
            normalDotHalf = ndh,
            shininess = sh,
            capped = capped,
            clamped = clamped,
        )
    }
}

/**
 * 一次镜面高光计算结果。
 *
 * @property intensity 高光强度，恒在 0..上限。
 * @property normalDotHalf 钳后的法线半程点积。
 * @property shininess 钳后的锐度。
 * @property capped 输出是否越出 0..上限被截断。
 * @property clamped 点积或锐度是否越界被钳制。
 */
data class SpecResult(
    val intensity: Double,
    val normalDotHalf: Double,
    val shininess: Double,
    val capped: Boolean,
    val clamped: Boolean,
)
