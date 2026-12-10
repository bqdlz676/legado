package io.legado.app.core.a2.lodb2

/**
 * 跨层淡入淡出权重对。
 *
 * @param low 低层序号
 * @param high 高层序号
 * @param weightLow 低层权重（归一后）
 * @param weightHigh 高层权重（归一后）
 * @param renormalized 原始权重和不为 1，已按比例归一
 * @param overlap 两层序号相同，处于重叠区而非真正跨层过渡
 */
data class FadePair(
    val low: Int,
    val high: Int,
    val weightLow: Double,
    val weightHigh: Double,
    val renormalized: Boolean,
    val overlap: Boolean,
)

/**
 * 跨层过渡权重计算器。
 *
 * 为什么权重必须归一到和为 1：两层混合时颜色按权重插值，权重和大于 1 会提亮、
 * 小于 1 会压暗，淡入淡出帧会一闪一闪。和偏离 1 时按比例摊平；权重和接近 0 没有
 * 可归一的方向，对半兜底，避免除零出 NaN。
 */
object CrossFade {

    /** 权重和与 1 的容差；小于此偏差视为已归一。 */
    private const val SUM_EPSILON: Double = 1e-6

    /**
     * 按过渡进度 [t]（[0,1]，0 全低层、1 全高层）求权重；t 越界钳到区间内。
     */
    fun byT(low: Int, high: Int, t: Double): FadePair {
        val clampedT = t.coerceIn(0.0, 1.0)
        val overlap = low == high
        return FadePair(
            low = low,
            high = high,
            weightLow = 1.0 - clampedT,
            weightHigh = clampedT,
            renormalized = false,
            overlap = overlap,
        )
    }

    /**
     * 按显式权重 [wLow]、[wHigh] 求过渡对。
     *
     * 权重和不为 1 标 renormalized 并按比例归一；和接近 0 对半兜底；两层同号标 overlap。
     */
    fun byWeights(low: Int, high: Int, wLow: Double, wHigh: Double): FadePair {
        val overlap = low == high
        val sum = wLow + wHigh
        val renormalized = kotlin.math.abs(sum - 1.0) > SUM_EPSILON
        if (sum <= SUM_EPSILON) {
            return FadePair(low, high, 0.5, 0.5, renormalized = true, overlap = overlap)
        }
        return FadePair(
            low = low,
            high = high,
            weightLow = wLow / sum,
            weightHigh = wHigh / sum,
            renormalized = renormalized,
            overlap = overlap,
        )
    }
}
