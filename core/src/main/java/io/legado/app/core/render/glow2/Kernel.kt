package io.legado.app.core.render.glow2

import kotlin.math.exp

/**
 * 一维高斯核结果。
 *
 * @param radius 生效半径（已钳到 [0, 64]）
 * @param weights 归一化权重，下标 0..2r 对应偏移 −r..r
 * @param capped 原始半径是否超过上限 64 被截顶
 * @param degenerate 归一化分母为 0，退化为全 0 核（不下溢为 NaN）
 */
data class Kernel2(
    val radius: Int,
    val weights: DoubleArray,
    val capped: Boolean,
    val degenerate: Boolean,
) {

    companion object {
        /** 半径硬上限：防核宽失控拖垮卷积；64 已覆盖常见辉光半径。 */
        const val MAX_RADIUS = 64

        /**
         * 生成一维高斯核。
         *
         * @param radius 半径；负数按 0 处理，超过 [MAX_RADIUS] 截顶并标 [Kernel2.capped]
         * @param sigma 标准差；≤0 或 NaN 回退 1.0，避免除以 0 或拿到非有限宽度
         */
        fun kernel(radius: Int, sigma: Double): Kernel2 {
            val capped = radius > MAX_RADIUS
            val r = radius.coerceIn(0, MAX_RADIUS)
            val s = if (sigma <= 0.0 || sigma.isNaN()) 1.0 else sigma

            val raw = (-r..r).map { off ->
                exp(-(off.toDouble() * off) / (2.0 * s * s))
            }
            val sum = raw.sum()

            // 归一和为 0（或非有限）：退化为全 0 核，不产生 NaN/Inf 权重。
            if (sum <= 0.0 || sum.isNaN()) {
                return Kernel2(r, DoubleArray(2 * r + 1) { 0.0 }, capped, degenerate = true)
            }
            val weights = raw.map { it / sum }.toDoubleArray()
            return Kernel2(r, weights, capped, degenerate = false)
        }
    }
}
