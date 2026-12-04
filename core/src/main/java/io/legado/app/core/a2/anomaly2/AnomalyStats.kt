package io.legado.app.core.a2.anomaly2

/**
 * 异常检测链路只读统计快照。
 *
 * @param detectCount 检测次数
 * @param outlierCount 判为离群次数
 * @param sparseCount 样本不足未判定次数
 * @param degenerateCount 基线无离散度兜底次数
 * @param invalidCount 阈值非法兜底次数
 * @param avgDeviation 平均偏差 = 偏差总和 / 检测次数；无记录为 0，不除零
 * @param anomalyRatio 异常比例 = 离群次数 / 检测次数；无记录为 0
 */
data class AnomalyStats(
    val detectCount: Int,
    val outlierCount: Int,
    val sparseCount: Int,
    val degenerateCount: Int,
    val invalidCount: Int,
    val avgDeviation: Double,
    val anomalyRatio: Double,
) {

    companion object {

        /** 空基线：计数归零、平均偏差与异常比例为 0。 */
        val Empty: AnomalyStats = AnomalyStats(0, 0, 0, 0, 0, 0.0, 0.0)

        /** 由累加器装快照；检测为零时均值与比例交归零口径，堵住除零。 */
        fun snapshot(
            detectCount: Int,
            outlierCount: Int,
            sparseCount: Int,
            degenerateCount: Int,
            invalidCount: Int,
            deviationSum: Double,
        ): AnomalyStats {
            val avgDeviation = if (detectCount > 0) deviationSum / detectCount else 0.0
            val ratio = if (detectCount > 0) outlierCount.toDouble() / detectCount else 0.0
            return AnomalyStats(
                detectCount = detectCount,
                outlierCount = outlierCount,
                sparseCount = sparseCount,
                degenerateCount = degenerateCount,
                invalidCount = invalidCount,
                avgDeviation = avgDeviation,
                anomalyRatio = ratio,
            )
        }
    }
}

/**
 * 异常检测期统计累加器：两路检测器结果同条到达，就地递增后取快照冻结一帧。
 */
class AnomalyStatsRecorder {

    private var detectCount = 0
    private var outlierCount = 0
    private var sparseCount = 0
    private var degenerateCount = 0
    private var invalidCount = 0
    private var deviationSum = 0.0

    /** 记一轮标准差检测：累加计数、离群 / 样本不足 / 阈值非法标记与偏差。 */
    fun recordDetect(result: DetectResult) {
        detectCount += 1
        if (result.outlier) outlierCount += 1
        if (result.sparse) sparseCount += 1
        if (result.invalid) invalidCount += 1
        deviationSum += result.deviation
    }

    /** 记一轮稳健 z 检测：degenerate 与 outlier 标记并入同一本账。 */
    fun recordZ(result: ZScoreResult, deviation: Double) {
        detectCount += 1
        if (result.outlier) outlierCount += 1
        if (result.degenerate) degenerateCount += 1
        deviationSum += deviation
    }

    /** 复制当前计数为只读快照；无检测时平均偏差与异常比例交归零口径。 */
    fun snapshot(): AnomalyStats {
        if (detectCount == 0) return AnomalyStats.Empty
        return AnomalyStats.snapshot(
            detectCount = detectCount,
            outlierCount = outlierCount,
            sparseCount = sparseCount,
            degenerateCount = degenerateCount,
            invalidCount = invalidCount,
            deviationSum = deviationSum,
        )
    }
}
