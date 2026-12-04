package io.legado.app.core.compute.mat2

/**
 * 矩阵求解画像只读快照。
 *
 * @param decompositionCount 上报求解/分解次数
 * @param singularCount 奇异（对角近零）次数
 * @param condEstimate 条件数粗值：历次条件数粗值均值；无记录时为 0，不除零
 */
data class MatStats(
    val decompositionCount: Long,
    val singularCount: Long,
    val condEstimate: Double,
) {
    companion object {
        /** 空基线：三项归零。 */
        val Empty: MatStats = MatStats(0, 0, 0.0)
    }
}

/**
 * 矩阵求解计数累加器：逐次求解上报奇异标记与条件数粗值。
 *
 * 条件数只取粗值（对角元量级比），不做完整 LU 估计；
 * 本层定位是画像计数，精细数值条件分析归后续线性代数层。
 */
class MatStatsRecorder {

    private var decompositionCount = 0L
    private var singularCount = 0L
    private var condSum = 0.0

    /** 上报一次求解；cond 为该次条件数粗值。 */
    fun record(singular: Boolean, cond: Double) {
        decompositionCount++
        if (singular) singularCount++
        condSum += cond
    }

    /** 取只读快照；条件数估计为历次粗值均值，无记录返 0。 */
    fun snapshot(): MatStats {
        val avg = if (decompositionCount == 0L) 0.0 else condSum / decompositionCount
        return MatStats(decompositionCount, singularCount, avg)
    }
}
