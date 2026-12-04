package io.legado.app.core.a2.anomaly2

import kotlin.math.abs

/**
 * 稳健 z 分数结果快照。
 *
 * @param z 基于中位数与绝对偏差（MAD）的稳健 z 分数；degenerate 时恒为 0
 * @param outlier 分数绝对值超阈值时置 true
 * @param degenerate MAD 为 0（样本无离散度）时置 true，记 0 分
 */
data class ZScoreResult(
    val z: Double,
    val outlier: Boolean,
    val degenerate: Boolean,
)

/**
 * 稳健 z 分数检测器：用中位数与 MAD 代替均值与标准差，抗极端值拉扯基线。
 *
 * 为什么不用均值方差：经典 z 分数的基线本身会被离群值带偏，极端值反而显得
 * 不离群；中位数与 MAD 只看次序与相对离散度，基线稳得多。
 */
object RobustZ {

    /** 阈值非法时退回的默认阈值。 */
    const val DEFAULT_THRESHOLD: Double = 3.0

    /** MAD 到标准差的换算系数：正态分布下 MAD ≈ 0.6745σ。 */
    private const val MAD_SCALE: Double = 0.6745

    /**
     * 计算稳健 z 分数并按阈值判离群。
     *
     * @param samples 基线样本；为空判 degenerate
     * @param value 待判值
     * @param threshold 离群阈值；≤0 退回 DEFAULT_THRESHOLD
     */
    fun score(samples: List<Double>, value: Double, threshold: Double): ZScoreResult {
        if (samples.isEmpty()) {
            return ZScoreResult(z = 0.0, outlier = false, degenerate = true)
        }
        val median = median(samples)
        val mad = median(samples.map { abs(it - median) })
        if (mad == 0.0) {
            return ZScoreResult(z = 0.0, outlier = false, degenerate = true)
        }
        val z = MAD_SCALE * (value - median) / mad
        val effThreshold = if (threshold <= 0.0) DEFAULT_THRESHOLD else threshold
        return ZScoreResult(z = z, outlier = abs(z) > effThreshold, degenerate = false)
    }

    /** 中位数：偶数条取中间两值平均，保证对称样本基线居中。 */
    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }
}
