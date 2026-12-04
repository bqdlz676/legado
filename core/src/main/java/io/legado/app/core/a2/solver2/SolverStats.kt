package io.legado.app.core.a2.solver2

/**
 * 求解画像只读快照。
 *
 * @param solveCount 有效求解次数（invalid 不计入）
 * @param notConvergedCount 松弛未收敛次数
 * @param unstableCount 热扩散触发稳定缩步次数
 * @param invalidCount 非法求解次数
 * @param avgIterations 有效松弛求解的平均迭代步数；无有效求解为 0
 * @param finalResidual 末次松弛残差（最大更新量）；无松弛记录为 0
 */
data class SolverStats(
    val solveCount: Long,
    val notConvergedCount: Long,
    val unstableCount: Long,
    val invalidCount: Long,
    val avgIterations: Double,
    val finalResidual: Double,
) {

    companion object {
        /** 空基线：计数归零、均值与残差记 0，避免下游对 null 快照拆字段。 */
        val Empty: SolverStats = SolverStats(0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 求解事件累加器：松弛与热扩散两路事件就地上报，[snapshot] 冻结一帧。
 * 本件只计数与求均值，收敛口径归 [JacobiRelax]，稳定口径归 [HeatDiffusion]。
 */
class SolverStatsRecorder {

    private var solveCount = 0L
    private var notConvergedCount = 0L
    private var unstableCount = 0L
    private var invalidCount = 0L
    private var iterationSum = 0L
    private var relaxSolveCount = 0L
    private var finalResidual = 0.0

    /** 上报一次松弛求解；invalid 只累计 invalid，不占求解次数与步数均值。 */
    fun recordRelax(result: RelaxResult) {
        if (result.invalid) {
            invalidCount++
            return
        }
        solveCount++
        relaxSolveCount++
        iterationSum += result.iterations
        finalResidual = result.residual
        if (result.notConverged) notConvergedCount++
    }

    /** 上报一次热扩散；invalid 只累计 invalid；缩步事件计入 unstable。 */
    fun recordHeat(result: HeatResult) {
        if (result.invalid) {
            invalidCount++
            return
        }
        solveCount++
        if (result.unstable) unstableCount++
    }

    /** 取只读快照；无松弛记录时均值与残差记 0，不除零。 */
    fun snapshot(): SolverStats {
        val avgIterations = if (relaxSolveCount == 0L) 0.0 else iterationSum.toDouble() / relaxSolveCount
        return SolverStats(
            solveCount = solveCount,
            notConvergedCount = notConvergedCount,
            unstableCount = unstableCount,
            invalidCount = invalidCount,
            avgIterations = avgIterations,
            finalResidual = finalResidual,
        )
    }
}
