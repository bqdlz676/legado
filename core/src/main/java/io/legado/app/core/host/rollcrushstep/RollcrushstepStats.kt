package io.legado.app.core.host.rollcrushstep

/** 分阶落档汇总：统计各工序阶位与细度档的批次分布，空列表回零值不抛异常。 */
class RollcrushstepStats {

    /** 分布摘要：两张分桶表按固定枚举顺序建键，便于台账同列对比。 */
    data class StepSummary(
        val totalCount: Int,
        val stageCounts: Map<MillStage, Int>,
        val gradeCounts: Map<PowderGrade, Int>,
        val ultraFineCount: Int,
        val invalidMeshCount: Int,
        val backlogCount: Int,
        val averageProgress: Double
    )

    /** 汇总入口：逐条归类；目数非法的批次计入 invalidMeshCount 单独留痕。 */
    fun summarize(results: List<RollcrushstepResult>): StepSummary {
        val host = RollcrushstepHost()
        val stageCounts = host.stageOrder().associateWith { stage ->
            results.count { it.stage == stage }
        }
        val gradeCounts = host.gradeOrder().associateWith { grade ->
            results.count { it.grade == grade }
        }
        val invalidMeshCount = results.count { it.boundaryNote.contains("非法") }
        val backlog = results.count { it.stage == MillStage.CLEAN || it.stage == MillStage.LOAD }
        val averageProgress = averageProgress(results)
        return StepSummary(
            totalCount = results.size,
            stageCounts = stageCounts,
            gradeCounts = gradeCounts,
            ultraFineCount = gradeCounts[PowderGrade.ULTRA_FINE] ?: 0,
            invalidMeshCount = invalidMeshCount,
            backlogCount = backlog,
            averageProgress = averageProgress
        )
    }

    /**
     * 工序推进检查：给出一批次在五阶上的分布，判断是否存在"未投料先记过筛"的跳阶痕迹。
     * 口径：CLEAN/LOAD 有记录时，COARSE/FINE/SIFT 也允许并存（返工复测），
     * 但若后段阶位有记录而前段为空，返回 true 提示台账复核。
     */
    fun hasStageGap(results: List<RollcrushstepResult>): Boolean {
        if (results.isEmpty()) return false
        val host = RollcrushstepHost()
        val order = host.stageOrder()
        val seen = BooleanArray(order.size)
        results.forEach { result ->
            val index = order.indexOf(result.stage)
            if (index >= 0) seen[index] = true
        }
        var laterSeen = false
        for (index in order.indices.reversed()) {
            if (seen[index]) laterSeen = true
            else if (laterSeen) return true
        }
        return false
    }

    /** 细度达标率：达到细粉及以上（FINE/ULTRA_FINE）的批次占比，空列表记 0。 */
    fun fineRate(results: List<RollcrushstepResult>): Double {
        if (results.isEmpty()) return 0.0
        val fineEnough = results.count {
            it.grade == PowderGrade.FINE || it.grade == PowderGrade.ULTRA_FINE
        }
        return fineEnough.toDouble() / results.size
    }

    /** 各阶位停留占比：按五阶固定建键，空列表各档记 0，分母为有效批次数。 */
    fun stageDwellPercent(results: List<RollcrushstepResult>): Map<MillStage, Double> {
        val host = RollcrushstepHost()
        if (results.isEmpty()) {
            return host.stageOrder().associateWith { 0.0 }
        }
        return host.stageOrder().associateWith { stage ->
            results.count { it.stage == stage }.toDouble() / results.size
        }
    }

    /** 各细度档分布占比：由粗到细固定建键，供饼图台账直接取用。 */
    fun gradeHistogram(results: List<RollcrushstepResult>): Map<PowderGrade, Double> {
        val host = RollcrushstepHost()
        if (results.isEmpty()) {
            return host.gradeOrder().associateWith { 0.0 }
        }
        return host.gradeOrder().associateWith { grade ->
            results.count { it.grade == grade }.toDouble() / results.size
        }
    }

    /** 积压批次：仍停在净槽或投料阶的批次数，用于排产提示。 */
    fun backlog(results: List<RollcrushstepResult>): Int {
        return results.count { it.stage == MillStage.CLEAN || it.stage == MillStage.LOAD }
    }

    /** 平均工序进度：按各阶 progressRatio 求均值，空列表记 0。 */
    fun averageProgress(results: List<RollcrushstepResult>): Double {
        if (results.isEmpty()) return 0.0
        val host = RollcrushstepHost()
        val sum = results.sumOf { host.progressOf(it.stage).progressRatio }
        return sum / results.size
    }

    /** 升级达标批次数：落在细粉或极细粉档的批次，与 fineRate 口径互补，这里给绝对数。 */
    fun upgradedCount(results: List<RollcrushstepResult>): Int {
        return results.count {
            it.grade == PowderGrade.FINE || it.grade == PowderGrade.ULTRA_FINE
        }
    }

    /**
     * 批次工序工时估算合计：按各批当前阶位的权重折算基础工时后求和。
     * 基础工时由调用方按批次台账传入；空列表回 0，不虚构标准工时。
     */
    fun estimatedStageMinutes(results: List<RollcrushstepResult>, baseMinutes: Double): Double {
        if (results.isEmpty()) return 0.0
        val host = RollcrushstepHost()
        return results.sumOf { host.estimateStageMinutes(it.stage, baseMinutes) }
    }
}
