package io.legado.app.core.a2.anomaly2

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 均值 ± k 倍标准差离群判定结果快照。
 *
 * @param outlier 落在区间外判离群；sparse 样本不做判定恒为 false
 * @param sparse 样本数 <3 时置 true，样本不足不做离群判定
 * @param invalid k ≤0 时置 true，阈值退回默认 3 倍
 * @param deviation 待判值与样本均值的绝对偏差，供统计层累加
 * @param appliedK 实际生效的倍数；invalid 时为默认阈值
 */
data class DetectResult(
    val outlier: Boolean,
    val sparse: Boolean,
    val invalid: Boolean,
    val deviation: Double,
    val appliedK: Double,
)

/**
 * 经典标准差离群检测器：样本均值 ± k 倍标准差为正常区间。
 *
 * 为什么样本数 <3 不判定：一两个样本估出的均值与方差本身不稳，离群结论没有
 * 统计意义；标 sparse 交上层攒够样本再判，而不是硬出一个红/绿结论。
 */
object OutlierDetect {

    /** k 非法时退回的默认倍数：3σ 为通用离群口径。 */
    const val DEFAULT_K: Double = 3.0

    /**
     * 判定单个待判值是否离群。
     *
     * @param samples 基线样本；少于 3 条标 sparse
     * @param value 待判值
     * @param k 离群倍数；≤0 判 invalid 退回 DEFAULT_K
     */
    fun detect(samples: List<Double>, value: Double, k: Double): DetectResult {
        val invalid = k <= 0.0
        val appliedK = if (invalid) DEFAULT_K else k
        if (samples.size < 3) {
            val mean = if (samples.isEmpty()) value else samples.average()
            return DetectResult(
                outlier = false,
                sparse = true,
                invalid = invalid,
                deviation = abs(value - mean),
                appliedK = appliedK,
            )
        }
        val mean = samples.average()
        val variance = samples.map { (it - mean) * (it - mean) }.average()
        val std = sqrt(variance)
        val deviation = abs(value - mean)
        // 标准差为 0 时全体样本同值：待判值不同即离群，避免除零放大。
        val outlier = if (std == 0.0) value != mean else deviation > appliedK * std
        return DetectResult(
            outlier = outlier,
            sparse = false,
            invalid = invalid,
            deviation = deviation,
            appliedK = appliedK,
        )
    }
}
