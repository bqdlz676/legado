package io.legado.app.core.host.ridgecapstep

/**
 * 铺瓦分阶汇总（Stats 层）。
 *
 * 面向一批屋面的排程统计：各档数量、加固占比、边界工况次数、平均坡角，
 * 以及工时系数合计与注意事项条目规模，供用工估算与安全交底复核。
 */

/**
 * 分阶汇总结果。
 * @param sampleCount 参与汇总条数（含失败条）
 * @param validCount 成功落档条数
 * @param gradeBreakdown 各档条数，键为档级、值为条数
 * @param reinforcementCount 需要加固的条数
 * @param boundaryHitCount 恰在档界上的条数
 * @param meanAngleDeg 成功条坡角算术平均（度）；无有效条时为 0
 * @param effortCoeffSum 有效条工时系数之和，用于按垄位折算用工
 * @param avgEffortCoeff 有效条平均工时系数
 * @param estimatedHoursTotal 有效条估算用工合计（工时）
 * @param avgHoursPerRoof 有效条单坡平均用工（工时）
 * @param stepMinutesTotal 有效条五阶节拍合计（分钟）
 * @param avgStepMinutes 有效条单坡平均节拍（分钟）
 * @param checklistItems 有效条注意事项条目总数
 * @param errBreakdown 各错误码次数
 */
data class RidgecapStats(
    val sampleCount: Int,
    val validCount: Int,
    val gradeBreakdown: Map<RidgeGrade, Int>,
    val reinforcementCount: Int,
    val boundaryHitCount: Int,
    val meanAngleDeg: Double,
    val effortCoeffSum: Double,
    val avgEffortCoeff: Double,
    val estimatedHoursTotal: Double,
    val avgHoursPerRoof: Double,
    val stepMinutesTotal: Int,
    val avgStepMinutes: Double,
    val checklistItems: Int,
    val errBreakdown: Map<RidgecapErr, Int>
) {
    val invalidCount: Int
        get() = sampleCount - validCount

    /** 加固条在有效条中的占比；无有效条时返回 0，避免除零。 */
    fun reinforcementRatio(): Double {
        if (validCount == 0) return 0.0
        return reinforcementCount.toDouble() / validCount
    }

    /** 陡坡及以上条数：从档级分布里累加两档，口径与 Host 高危分组一致。 */
    fun steepCount(): Int =
        (gradeBreakdown[RidgeGrade.STEEP] ?: 0) +
            (gradeBreakdown[RidgeGrade.PRECIPITOUS] ?: 0)

    /** 陡坡及以上占有效条比例；无有效条时返回 0。 */
    fun steepRatio(): Double {
        if (validCount == 0) return 0.0
        return steepCount().toDouble() / validCount
    }
}

/** 汇总计算器，纯函数式：同批结果重复汇总结果一致。 */
class RidgecapStatsHost {

    /**
     * 汇总多条分阶结果。
     *
     * 失败条不进档级与坡角平均，但计入错误分布；
     * 边界命中与加固标记单独计数，便于排程时单独抽取高危工况。
     * 空列表返回全零确定对象，不抛异常。
     */
    fun summarize(results: List<RidgecapStepResult>, angles: List<Double>): RidgecapStats {
        if (results.isEmpty()) {
            return emptyStats()
        }

        var valid = 0
        var reinforce = 0
        var boundary = 0
        var angleSum = 0.0
        var angleCount = 0
        var coeffSum = 0.0
        var hoursSum = 0.0
        var minutesSum = 0
        var checklistCount = 0
        val gradeMap = HashMap<RidgeGrade, Int>()
        val errMap = HashMap<RidgecapErr, Int>()

        for ((index, r) in results.withIndex()) {
            errMap[r.err] = (errMap[r.err] ?: 0) + 1
            if (!r.isValid) continue

            valid += 1
            gradeMap[r.grade] = (gradeMap[r.grade] ?: 0) + 1
            if (r.reinforcement) reinforce += 1
            if (r.boundaryHit) boundary += 1
            coeffSum += r.effortCoeff
            hoursSum += r.estimatedManHours
            minutesSum += r.stepMinutes
            checklistCount += r.checklist.size

            // 坡角平均取有效条；angles 与 results 一一对应，越界下标按缺值跳过。
            if (index < angles.size && !angles[index].isNaN()) {
                angleSum += angles[index]
                angleCount += 1
            }
        }

        val meanAngle = if (angleCount == 0) 0.0 else angleSum / angleCount
        val avgCoeff = if (valid == 0) 0.0 else coeffSum / valid
        val avgHours = if (valid == 0) 0.0 else hoursSum / valid
        val avgMinutes = if (valid == 0) 0.0 else minutesSum.toDouble() / valid
        return RidgecapStats(
            sampleCount = results.size,
            validCount = valid,
            gradeBreakdown = gradeMap,
            reinforcementCount = reinforce,
            boundaryHitCount = boundary,
            meanAngleDeg = meanAngle,
            effortCoeffSum = coeffSum,
            avgEffortCoeff = avgCoeff,
            estimatedHoursTotal = hoursSum,
            avgHoursPerRoof = avgHours,
            stepMinutesTotal = minutesSum,
            avgStepMinutes = avgMinutes,
            checklistItems = checklistCount,
            errBreakdown = errMap
        )
    }

    /** 空批兜底：全零、空分布表。 */
    private fun emptyStats(): RidgecapStats = RidgecapStats(
        sampleCount = 0,
        validCount = 0,
        gradeBreakdown = emptyMap(),
        reinforcementCount = 0,
        boundaryHitCount = 0,
        meanAngleDeg = 0.0,
        effortCoeffSum = 0.0,
        avgEffortCoeff = 0.0,
        estimatedHoursTotal = 0.0,
        avgHoursPerRoof = 0.0,
        stepMinutesTotal = 0,
        avgStepMinutes = 0.0,
        checklistItems = 0,
        errBreakdown = emptyMap()
    )
}
