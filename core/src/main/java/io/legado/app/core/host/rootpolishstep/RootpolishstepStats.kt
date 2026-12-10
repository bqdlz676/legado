package io.legado.app.core.host.rootpolishstep

/** 分阶批次汇总：五阶各几件、有效几件、平均根径、平均工时、极巨几件。 */
data class RootpolishstepStats(
    val total: Int,
    val validCount: Int,
    val failCount: Int,
    val oversizedCount: Int,
    val avgDiameterMm: Double,
    val avgMinutes: Double,
    val stageCounts: Map<String, Int>,
    val minutesByStage: Map<String, Double>,
    val avgPlanLength: Double,
    val totalPlanMinutes: Double,
    val totalPlanAllowanceMm: Double,
    val avgPlanToolCount: Double,
    val firstStageCount: Int,
    val lastStageCount: Int
)

/** 汇总器。空批次返回零结构；阶计数按固定五阶顺序展开，缺阶记 0。 */
class RootpolishstepStatsHost {

    private val host = RootpolishstepHost()

    fun summarize(results: List<RootpolishstepResult>): RootpolishstepStats {
        val valid = results.filter { it.isValid }
        val fails = results.filter { !it.isValid }

        val counts = RootpolishstepStage.NAMES.associateWith { name ->
            valid.count { it.stageName == name }
        }
        val minutesByStage = RootpolishstepStage.NAMES.associateWith { name ->
            valid.filter { it.stageName == name }.map { it.estimateMinutes }.average()
        }
        val avgDiameter = if (valid.isEmpty()) 0.0 else valid.map { it.diameterMm }.sum() / valid.size
        val avgMinutes = if (valid.isEmpty()) 0.0 else valid.map { it.estimateMinutes }.sum() / valid.size

        val plans = valid.map { host.buildPlan(it.diameterMm) }
        val avgPlanLength = if (plans.isEmpty()) 0.0 else plans.map { it.items.size }.sum().toDouble() / plans.size
        val totalPlanMinutes = plans.sumOf { host.planTotalMinutes(it) }
        val totalAllowance = plans.sumOf { host.planAllowanceTotal(it) }
        val avgTools = if (plans.isEmpty()) 0.0 else plans.map { host.planToolCount(it) }.sum().toDouble() / plans.size
        val firstCount = valid.count { RootpolishstepStage.isFirstStage(it.stageIndex) }
        val lastCount = valid.count { RootpolishstepStage.isLastStage(it.stageIndex) }

        return RootpolishstepStats(
            total = results.size,
            validCount = valid.size,
            failCount = fails.size,
            oversizedCount = valid.count { it.oversized },
            avgDiameterMm = avgDiameter,
            avgMinutes = avgMinutes,
            stageCounts = counts,
            minutesByStage = minutesByStage,
            avgPlanLength = avgPlanLength,
            totalPlanMinutes = totalPlanMinutes,
            totalPlanAllowanceMm = totalAllowance,
            avgPlanToolCount = avgTools,
            firstStageCount = firstCount,
            lastStageCount = lastCount
        )
    }

    /** 取某一阶的全部定级件；阶名未知返回空列表。 */
    fun byStage(results: List<RootpolishstepResult>, stageName: String): List<RootpolishstepResult> =
        results.filter { it.isValid && it.stageName == stageName }

    /** 边界命中件清单：恰好压在四档边界上的料，供复核是否按高阶落位。 */
    fun boundaryHits(results: List<RootpolishstepResult>): List<RootpolishstepResult> =
        results.filter { it.isValid && it.boundaryHit }

    /** 批次覆盖到的工序阶数：五阶全到记 5，供判断这批料是否需要全工序排单。 */
    fun coveredStages(results: List<RootpolishstepResult>): Int =
        results.filter { it.isValid }.distinctBy { it.stageIndex }.size

    /** 某阶平均工时；该阶无件返回 0，不做除零。 */
    fun avgMinutesOfStage(results: List<RootpolishstepResult>, stageName: String): Double {
        val group = byStage(results, stageName)
        if (group.isEmpty()) return 0.0
        return group.map { it.estimateMinutes }.sum() / group.size
    }
}
