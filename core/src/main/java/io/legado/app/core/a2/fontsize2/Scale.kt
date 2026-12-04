package io.legado.app.core.a2.fontsize2

import kotlin.math.max
import kotlin.math.min

/**
 * 整体缩放（纯 JVM 内核，零平台依赖）。
 * 为什么缩放单独成件：阶梯是离散档位选择，缩放是基准字号乘系数的连续几何伸缩；
 * 两者标记位不同（clamped 越界就近档 / capped 超上下限截断），分件后统计不串桶。
 */
object Scale {

    /** 缩放后允许的字号下限（px），与阶梯最低档同口径。 */
    const val MIN_SIZE: Float = 12f

    /** 缩放后允许的字号上限（px），与阶梯最高档同口径。 */
    const val MAX_SIZE: Float = 24f

    /**
     * 缩放回执（不可变纯数据）。
     * @param base 基准字号（px）。
     * @param factor 缩放系数。
     * @param size 缩放并截断后的字号；invalid 时为 0。
     * @param capped 原始乘积越过 [MIN_SIZE] / [MAX_SIZE]，已夹回边界。
     * @param invalid 基准或系数非有限、非正；系数 ≤0 没有可缩放的方向。
     */
    data class Scaled(
        val base: Float,
        val factor: Float,
        val size: Float,
        val capped: Boolean,
        val invalid: Boolean,
    )

    /**
     * 收口缩放计算。
     * @param base 基准字号；非有限或 ≤0 判 [Scaled.invalid]。
     * @param factor 缩放系数；非有限或 ≤0 判 [Scaled.invalid]。
     */
    fun scale(base: Float, factor: Float): Scaled {
        if (!base.isFinite() || base <= 0f || !factor.isFinite() || factor <= 0f) {
            return Scaled(base = base, factor = factor, size = 0f, capped = false, invalid = true)
        }
        val raw = base * factor
        val capped = raw < MIN_SIZE || raw > MAX_SIZE
        val size = min(MAX_SIZE, max(MIN_SIZE, raw))
        return Scaled(base = base, factor = factor, size = size, capped = capped, invalid = false)
    }
}
