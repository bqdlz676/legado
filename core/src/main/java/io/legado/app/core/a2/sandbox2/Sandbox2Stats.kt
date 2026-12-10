package io.legado.app.core.a2.sandbox2

/**
 * 沙箱演化域只读统计快照。
 *
 * 为什么做成不可变快照：统计件被回放层与观察层随时读取，字段全只读，避免上层顺手改计数
 * 造成显示值与演化记录脱节；空批归 [EMPTY]，各计数归零、均值为 0。
 *
 * @param stepCount 累计推进步数
 * @param clampLowCount 夹到下限的步数
 * @param clampHighCount 夹到上限的步数
 * @param invalidCount 非法兜底（invalid）批次数
 * @param finalPopulation 最近一批末步种群规模
 * @param avgPopulation 批次平均种群规模（按步摊，零步为 0）
 * @param peakPopulation 历史最高种群规模（零步为 0）
 */
data class Sandbox2Stats(
    val stepCount: Int,
    val clampLowCount: Int,
    val clampHighCount: Int,
    val invalidCount: Int,
    val finalPopulation: Double,
    val avgPopulation: Double,
    val peakPopulation: Double,
) {

    companion object {
        /** 空批基线：全部归零，供空态与兜底直接复用。 */
        val EMPTY = Sandbox2Stats(
            stepCount = 0,
            clampLowCount = 0,
            clampHighCount = 0,
            invalidCount = 0,
            finalPopulation = 0.0,
            avgPopulation = 0.0,
            peakPopulation = 0.0,
        )
    }

    /** 是否有任何上报步数；空批上层可直接走兜底展示。 */
    val nonEmpty: Boolean
        get() = stepCount > 0

    /** 夹取步数占比（上下限合计）；零步为 0，不除零。 */
    fun clampShare(): Double {
        if (stepCount == 0) return 0.0
        return (clampLowCount + clampHighCount).toDouble() / stepCount
    }

    /** 非法批次占比；零步为 0，不除零。 */
    fun invalidShare(batchCount: Int): Double =
        if (batchCount == 0) 0.0 else invalidCount.toDouble() / batchCount
}

/**
 * 演化统计累加器：逐批上报演化报告，冻结一帧只读快照。
 *
 * 为什么均值按步摊而不是按批摊：一批可能跨多步，按批摊会让长批与短批等权；这里把每步
 * 种群规模累加后除以总步数，均值口径与步数对齐。
 */
class Sandbox2StatsRecorder {

    private var stepCount = 0
    private var clampLowCount = 0
    private var clampHighCount = 0
    private var invalidCount = 0
    private var finalPopulation = 0.0
    private var populationSum = 0.0
    private var peakPopulation = 0.0

    /**
     * 上报一批演化结果：累计步数、夹取计数、种群规模、峰值与批次三态。
     */
    fun record(report: BatchReport) {
        stepCount += report.steps.size
        clampLowCount += report.clampLowCount
        clampHighCount += report.clampHighCount
        if (report.verdict == Sandbox2Verdict.Invalid) {
            invalidCount++
        }
        finalPopulation = report.finalState.population
        populationSum += report.steps.sumOf { it.state.population }
        report.steps.forEach { step ->
            if (step.state.population > peakPopulation) {
                peakPopulation = step.state.population
            }
        }
    }

    /** 取当前计数只读快照；平均种群按步数摊，零步返 0，不除零。 */
    fun snapshot(): Sandbox2Stats {
        val avg = if (stepCount == 0) 0.0 else populationSum / stepCount
        return Sandbox2Stats(
            stepCount = stepCount,
            clampLowCount = clampLowCount,
            clampHighCount = clampHighCount,
            invalidCount = invalidCount,
            finalPopulation = finalPopulation,
            avgPopulation = avg,
            peakPopulation = peakPopulation,
        )
    }
}
