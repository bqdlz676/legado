package io.legado.app.core.host.needlemagnetstep

/**
 * 分阶结果统计：累计提交、成功失败、各阶分布、平均残余偏角、终校占比。
 *
 * 口径：失败提交计入提交总数；阶分布与偏角合计只收成功判定。
 */
class NeedleMagnetStepStats {

    private var submissions: Int = 0
    private var successCount: Int = 0
    private var errorCount: Int = 0
    private val stageCount: MutableMap<String, Int> = mutableMapOf()
    private var absErrorSum: Double = 0.0
    private var measuredCount: Int = 0
    private var finalCount: Int = 0

    /** 记录一次分阶结果。
     *  为什么错误结果也计 submissions：分阶成功率是校针流程收口指标，
     *  分母必须含全部提交；阶分布与偏角合计只收成功条目。 */
    fun record(result: NeedleMagnetStepResult) {
        submissions += 1
        if (result.ok) {
            successCount += 1
            stageCount[result.stage.label] =
                (stageCount[result.stage.label] ?: 0) + 1
            absErrorSum += result.absoluteError
            measuredCount += 1
            if (result.isFinalCalibration()) finalCount += 1
        } else {
            errorCount += 1
        }
    }

    /** 批量记录：逐条委托 [record]。 */
    fun recordAll(results: List<NeedleMagnetStepResult>) {
        results.forEach { record(it) }
    }

    /** 成功率：成功 / 全部提交；空账回落 0.0。 */
    fun successRate(): Double {
        if (submissions == 0) return 0.0
        return successCount.toDouble() / submissions.toDouble()
    }

    /** 成功判定条数。 */
    fun measuredCount(): Int = measuredCount

    /** 平均残余偏角：绝对值合计 / 成功条数；无条目回落 0.0。 */
    fun averageAbsError(): Double {
        if (measuredCount == 0) return 0.0
        return absErrorSum / measuredCount.toDouble()
    }

    /** 终校占比：校偏阶条数 / 成功条数；无条目回落 0.0。 */
    fun finalCalibrationShare(): Double {
        if (measuredCount == 0) return 0.0
        return finalCount.toDouble() / measuredCount.toDouble()
    }

    /** 指定阶的条数；未出现回落 0。 */
    fun countOfStage(stage: NeedleMagnetStepStage): Int {
        return stageCount[stage.label] ?: 0
    }

    /** 阶分布不可变快照。 */
    fun stageDistribution(): Map<String, Int> = stageCount.toMap()

    /** 导出只读快照。 */
    fun snapshot(): NeedleMagnetStepStatsSnapshot {
        return NeedleMagnetStepStatsSnapshot(
            submissions = submissions,
            successCount = successCount,
            errorCount = errorCount,
            successRate = successRate(),
            measuredCount = measuredCount,
            averageAbsError = averageAbsError(),
            finalCalibrationShare = finalCalibrationShare(),
            stageDistribution = stageCount.toMap()
        )
    }

    /** 清空累计：复位全部计数、合计与分布表。 */
    fun reset() {
        submissions = 0
        successCount = 0
        errorCount = 0
        stageCount.clear()
        absErrorSum = 0.0
        measuredCount = 0
        finalCount = 0
    }

    /** 合并另一统计：计数与合计相加，阶分布按阶名累加。 */
    fun merge(other: NeedleMagnetStepStats) {
        submissions += other.submissions
        successCount += other.successCount
        errorCount += other.errorCount
        absErrorSum += other.absErrorSum
        measuredCount += other.measuredCount
        finalCount += other.finalCount
        other.stageCount.forEach { (label, c) ->
            stageCount[label] = (stageCount[label] ?: 0) + c
        }
    }
}

/** 统计只读快照：字段全部为 val。 */
data class NeedleMagnetStepStatsSnapshot(
    val submissions: Int,
    val successCount: Int,
    val errorCount: Int,
    val successRate: Double,
    val measuredCount: Int,
    val averageAbsError: Double,
    val finalCalibrationShare: Double,
    val stageDistribution: Map<String, Int>
) {
    companion object {
        /** 空账快照：字段全零，分布表为空。 */
        val Empty: NeedleMagnetStepStatsSnapshot = NeedleMagnetStepStatsSnapshot(
            submissions = 0,
            successCount = 0,
            errorCount = 0,
            successRate = 0.0,
            measuredCount = 0,
            averageAbsError = 0.0,
            finalCalibrationShare = 0.0,
            stageDistribution = emptyMap()
        )
    }

    /** 是否空账。 */
    fun isEmpty(): Boolean = submissions == 0

    /** 出现最多的阶名；空账回落空串。 */
    fun dominantStage(): String {
        if (stageDistribution.isEmpty()) return ""
        return stageDistribution.entries.maxByOrNull { it.value }?.key ?: ""
    }
}
