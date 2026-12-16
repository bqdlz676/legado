package io.legado.app.core.text.layout.inkbleed

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.pow

/**
 * 二维离散扩散核：按墨量分级半径取形，x 向（纤维方向）权重乘各向异性后整核重归一，
 * 权重和恰为 1（误差不超可注入容差）。
 *
 * 退化口径：
 *  - 半径 0 → 1×1 单位核，标 [Kernel2D.identity]；
 *  - 归一后和与 1 差值超容差判 [Kernel2D.denorm]，再整核归一一次后回交，不再迭代；
 *  - 非法规格 / 原始权重和非正 → 退化为单位核，不抛。
 */
object Kernel {

    /** 默认归一容差：权重和与 1.0 差超此值判 denorm。 */
    const val DEFAULT_EPS: Double = 1e-6

    /**
     * @param spec 洇墨规格；非法规格返单位核。
     * @param ink 墨量 0..1，决定半径分级（浓墨直接走单位核）。
     * @param epsilon 归一容差，可注入便于边界对账。
     */
    fun kernel(spec: BleedSpec, ink: Double, epsilon: Double = DEFAULT_EPS): Kernel2D {
        val radius = spec.radiusFor(ink)
        if (spec.invalid || radius.radiusPx <= 0.0) {
            return Kernel2D(size = 1, weights = listOf(1.0), identity = true, denorm = false)
        }

        val half = maxOf(1, ceil(radius.radiusPx).toInt())
        val side = 2 * half + 1
        val sigma = maxOf(half / 2.0, 0.5)
        val anisotropy = spec.anisotropy.coerceIn(BleedSpec.ANISOTROPY_MIN, BleedSpec.ANISOTROPY_MAX)

        val raw = ArrayList<Double>(side * side)
        var sum = 0.0
        for (dy in -half..half) {
            for (dx in -half..half) {
                val gaussian = exp(-(dx * dx + dy * dy).toDouble() / (2.0 * sigma * sigma))
                // x 向偏移越大，各向异性抬得越多：沿纤维方向铺得开，横向收得住。
                val stretch = anisotropy.pow(abs(dx).toDouble())
                val w = gaussian * stretch
                raw += w
                sum += w
            }
        }

        if (!sum.isFinite() || sum <= 0.0) {
            val fallback = MutableList(side * side) { 0.0 }
            fallback[side * side / 2] = 1.0
            return Kernel2D(side, fallback, identity = false, denorm = true)
        }

        var weights = raw.map { it / sum }
        var denorm = false
        val normalizedSum = weights.sum()
        if (abs(normalizedSum - 1.0) > epsilon) {
            // 浮点尾差超差：整核再除一次回补到和 1；能量口径只兜这一次，不迭代。
            weights = weights.map { it / normalizedSum }
            denorm = true
        }
        return Kernel2D(side, weights, identity = false, denorm = denorm)
    }
}

/**
 * 二维核权重表，行优先存 `size × size`，中心落在下标 `(size / 2, size / 2)`。
 *
 * @param identity 单位核（1×1，权重 1.0）时为真。
 * @param denorm 首次归一后和与 1 超容差、已二次归一回补时为真。
 */
data class Kernel2D(
    val size: Int,
    val weights: List<Double>,
    val identity: Boolean,
    val denorm: Boolean,
) {
    /** 取 (x, y) 处权重；越界由调用方保证不发生（核内坐标恒在 [-half, half]）。 */
    fun at(x: Int, y: Int): Double = weights[y * size + x]
}
