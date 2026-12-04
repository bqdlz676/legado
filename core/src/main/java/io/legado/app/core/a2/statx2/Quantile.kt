package io.legado.app.core.a2.statx2

import kotlin.math.coerceIn

/**
 * 分位数结果。
 *
 * @param value 线性插值后的分位值；空样本为 NaN 占位
 * @param clamped 概率 p 越界 [0,1]，已钳到端点
 * @param empty 样本为空，无可统计内容
 */
data class QuantileValue(
    val value: Double,
    val clamped: Boolean,
    val empty: Boolean,
)

/**
 * 分位数计算器：线性插值法（与样本量 −1 索引对齐的常用口径）。
 *
 * 为什么用线性插值：样本排序后按位置 h = p·(n−1) 落位，相邻两点按小数部分插值，
 * 结果对样本次序不敏感，且在端点 p=0 / p=1 精确取最小、最大值。
 */
object Quantile {

    /**
     * 求 [samples] 的第 p 分位数。
     *
     * p 越界钳到 0..1 标 clamped；空样本返 NaN 占位并标 empty，不抛异常。
     */
    fun of(samples: List<Double>, p: Double): QuantileValue {
        if (samples.isEmpty()) {
            return QuantileValue(value = Double.NaN, clamped = false, empty = true)
        }
        val clamped = p < 0.0 || p > 1.0
        val pc = p.coerceIn(0.0, 1.0)
        val sorted = samples.sorted()
        val n = sorted.size
        if (n == 1) {
            return QuantileValue(sorted[0], clamped = clamped, empty = false)
        }
        val h = pc * (n - 1)
        val i = h.toInt()
        val frac = h - i
        val value = if (i >= n - 1) {
            sorted[n - 1]
        } else {
            sorted[i] + frac * (sorted[i + 1] - sorted[i])
        }
        return QuantileValue(value, clamped = clamped, empty = false)
    }
}
