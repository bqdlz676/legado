package io.legado.app.core.a2.statx2

import kotlin.math.sqrt

/**
 * 统计画像只读快照。
 *
 * @param statCount 统计上报总次数（分位数与直方图合计）
 * @param emptyCount 空样本（empty）次数
 * @param degenerateCount 全等退化（degenerate）次数
 * @param clampedCount 概率越界钳制（clamped）次数
 * @param invalidCount 非法箱数兜底（invalid）次数
 * @param mean 已提交样本的均值；无样本为 0，不除零
 * @param stdDev 总体标准差；无样本为 0
 * @param median 已提交样本的中位数；无样本为 0
 */
data class StatxStats(
    val statCount: Long,
    val emptyCount: Long,
    val degenerateCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val mean: Double,
    val stdDev: Double,
    val median: Double,
) {
    companion object {
        /** 空基线：计数归零、描述统计 0。 */
        val Empty: StatxStats = StatxStats(0, 0, 0, 0, 0, 0.0, 0.0, 0.0)
    }
}

/**
 * 统计画像累加器：分位数/直方图事件入账，描述统计另收样本后统一计算。
 *
 * 为什么描述统计与事件计数分开入口：分位数与直方图是逐条事件，均值/中位数需要
 * 全量样本集；混在同一入账口会迫使每条事件重复摊算全量，画像成本随条数平方涨。
 */
class StatxStatsRecorder {

    private var statCount = 0L
    private var emptyCount = 0L
    private var degenerateCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private val samples = mutableListOf<Double>()

    /** 上报一条分位数结果：累计空样本与越界钳制痕迹。 */
    fun recordQuantile(value: QuantileValue) {
        statCount++
        if (value.empty) emptyCount++
        if (value.clamped) clampedCount++
    }

    /** 上报一条直方图结果：累计退化与非法箱数痕迹。 */
    fun recordHistogram(result: HistogramResult) {
        statCount++
        if (result.degenerate) degenerateCount++
        if (result.invalid) invalidCount++
    }

    /** 提交参与均值/标准差/中位数计算的样本。 */
    fun submitSamples(values: List<Double>) {
        samples.addAll(values)
    }

    /** 取当前计数只读快照；描述统计按已提交样本算，无样本返 0。 */
    fun snapshot(): StatxStats {
        val n = samples.size
        val mean = if (n == 0) 0.0 else samples.sum() / n
        val variance = if (n == 0) 0.0 else samples.sumOf { (it - mean) * (it - mean) } / n
        val median = if (n == 0) 0.0 else medianOf(samples)
        return StatxStats(
            statCount = statCount,
            emptyCount = emptyCount,
            degenerateCount = degenerateCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            mean = mean,
            stdDev = sqrt(variance),
            median = median,
        )
    }

    /** 中位数：奇数取中位，偶数取两中位平均。 */
    private fun medianOf(values: List<Double>): Double {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid]
        else (sorted[mid - 1] + sorted[mid]) / 2.0
    }
}
