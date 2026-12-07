package io.legado.app.core.host.cliffstep

/**
 * cliffstep 只读快照：阶带边界、各阶计数与覆盖、逐点落阶结果与规则说明。
 * 全部字段为 val；错误分支返回空列表与零值默认，不出现 null。
 */
data class CliffStepStats(
    val error: StepError,
    val bands: List<StepBand>,
    val histogram: Map<StepLevel, Int>,
    val coverage: Map<StepLevel, Double>,
    val assignments: List<Int>,
    val cutPoints: List<Double>,
    val validCount: Int,
    val nanCount: Int,
    val minM: Double,
    val maxM: Double,
    val averageM: Double,
    val reliefM: Double,
    val bandWidths: List<Double>,
    val emptyBandCount: Int,
    val widestLevel: StepLevel,
    val levelCount: Int,
    val cutPointCount: Int,
    val ruleNote: String
) {
    /** 结果是否可用于渲染分层；仅 OK 且有有效点时为真。 */
    val isUsable: Boolean
        get() = error == StepError.OK && validCount > 0

    /** 某阶计数；未出现的阶返回 0，而不是缺键。 */
    fun countOf(level: StepLevel): Int = histogram[level] ?: 0

    /** 某阶覆盖比例；未出现的阶返回 0，便于画分层占比条。 */
    fun coverageOf(level: StepLevel): Double = coverage[level] ?: 0.0

    /** 各阶计数之和应等于有效点数；供自检与测试核对总量守恒。 */
    val histogramTotal: Int
        get() = histogram.values.sum()

    /** 覆盖比例之和应等于 1（浮点容差内）；防护归一化漏项。 */
    val coverageTotal: Double
        get() = coverage.values.sum()

    /** 逐点落阶条数应等于有效点数；NaN 不进入 assignments。 */
    val assignmentCount: Int
        get() = assignments.size

    /** 相邻阶带是否首尾相接；退化全平时带宽为零，相接关系仍成立。 */
    val bandsTouching: Boolean
        get() = bands.zipWithNext().all { (a, b) ->
            b.lowerM >= a.upperM - 1e-9 && b.lowerM <= a.upperM + 1e-9
        }

    /** 起伏度是否非负；防护缺测污染导致反向区间。 */
    val reliefNonNegative: Boolean
        get() = reliefM >= 0.0

    /** 最宽阶带的带宽；无阶带时取零。 */
    val widestBandWidth: Double
        get() = bandWidths.maxOrNull() ?: 0.0

    /** 实际出现过计数的阶别数量；全平时可能只有缓阶非零。 */
    val presentLevelCount: Int
        get() = histogram.count { it.value > 0 }

    /** 均值是否有限；空态默认零，不允许 NaN 或无穷进入展示层。 */
    val averageFinite: Boolean
        get() = averageM.isFinite()

    /** 阶带数量；错误快照为空表，正常应为五阶。 */
    val bandCount: Int
        get() = bands.size

    /** 最末切点高程；无切点时取零，供轮廓线右端刻度使用。 */
    val lastCutPoint: Double
        get() = cutPoints.lastOrNull() ?: 0.0

    /** 是否存在有效落阶点；空态与全缺测时为假。 */
    val hasValidCells: Boolean
        get() = validCount > 0
}
