package io.legado.app.core.a2.layer2

import kotlin.math.max

/**
 * 合成四型：正常（over）、正片叠底、滤色、叠加。
 *
 * 为什么只收这四型：它们是图层栈最常见的基线组合；变暗/变亮/差值等衍生型可在
 * 上层按同一通道口径另挂，本内核不做型目堆砌。
 */
enum class BlendMode {
    NORMAL, MULTIPLY, SCREEN, OVERLAY,
}

/**
 * 单通道合成回执。
 *
 * @param r/g/b 钳到 0..1 后的结果通道
 * @param alpha 钳到 0..1 后的不透明度
 * @param clamped 入参 alpha 越界（有限值但不在 0..1），已钳制
 * @param overflow 合成后原始通道峰值 >1，已钳回 1
 * @param peak 钳制前的原始通道峰值，供上层判断色阶外溢幅度
 * @param invalid 任一入参非有限值（NaN/±∞），结果按全透明兜底
 */
data class BlendResult(
    val r: Double,
    val g: Double,
    val b: Double,
    val alpha: Double,
    val clamped: Boolean,
    val overflow: Boolean,
    val peak: Double,
    val invalid: Boolean,
)

/**
 * 标量通道合成器：通道与不透明度均按 0..1 归一化口径，不接 ARGB。
 */
object Blend {

    fun blend(
        topR: Double,
        topG: Double,
        topB: Double,
        topAlpha: Double,
        bottomR: Double,
        bottomG: Double,
        bottomB: Double,
        mode: BlendMode,
    ): BlendResult {
        val inputs = listOf(topR, topG, topB, topAlpha, bottomR, bottomG, bottomB)
        if (inputs.any { !it.isFinite() }) {
            return BlendResult(0.0, 0.0, 0.0, 0.0, clamped = false, overflow = false, peak = 0.0, invalid = true)
        }
        val clamped = topAlpha < 0.0 || topAlpha > 1.0
        val alpha = topAlpha.coerceIn(0.0, 1.0)
        val rawR = over(alpha, channel(mode, topR, bottomR), bottomR)
        val rawG = over(alpha, channel(mode, topG, bottomG), bottomG)
        val rawB = over(alpha, channel(mode, topB, bottomB), bottomB)
        val peak = max(max(rawR, rawG), rawB)
        val overflow = peak > 1.0
        return BlendResult(
            r = rawR.coerceIn(0.0, 1.0),
            g = rawG.coerceIn(0.0, 1.0),
            b = rawB.coerceIn(0.0, 1.0),
            alpha = alpha,
            clamped = clamped,
            overflow = overflow,
            peak = peak,
            invalid = false,
        )
    }

    private fun channel(mode: BlendMode, top: Double, bottom: Double): Double = when (mode) {
        BlendMode.NORMAL -> top
        BlendMode.MULTIPLY -> top * bottom
        BlendMode.SCREEN -> 1.0 - (1.0 - top) * (1.0 - bottom)
        BlendMode.OVERLAY -> if (bottom <= 0.5) 2.0 * top * bottom else 1.0 - 2.0 * (1.0 - top) * (1.0 - bottom)
    }

    /** Porter-Duff over：混合色按 alpha 盖到底色上；底色保留 (1−α) 分量。 */
    private fun over(alpha: Double, blended: Double, bottom: Double): Double =
        alpha * blended + (1.0 - alpha) * bottom
}
