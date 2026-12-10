package io.legado.app.core.host.presspowderstep

/** 单阶计数：工序名、次数、占成功样本的份额，占比分母为成功条目数。 */
data class StageCount(
    val stage: PowderStage,
    val count: Int,
    val share: Double
)

/** 分阶批量统计：工序分布、主导工序、平均力度、边界命中次数。 */
data class StepStats(
    val total: Int,
    val successCount: Int,
    val failCount: Int,
    val stageCounts: List<StageCount>,
    val dominantStage: PowderStage?,
    val averageForce: Double,
    val boundaryHits: Int
)

/** 统计器：空样本返回全零确定对象；占比与均值分母为零时记零，不抛异常。 */
class PressPowderStepStats {

    fun summarize(results: List<StepResult>): StepStats {
        val successes = results.filter { it.ok }
        val total = results.size
        val success = successes.size
        val fail = total - success

        val counts = PowderStage.entries.map { stage ->
            val c = successes.count { it.stage == stage }
            StageCount(stage = stage, count = c, share = shareOf(c, success))
        }

        val dominant = counts.maxByOrNull { it.count }?.stage
        val avgForce = if (success > 0) successes.map { it.force }.average() else 0.0
        val hits = successes.count { it.boundaryHit }

        return StepStats(
            total = total,
            successCount = success,
            failCount = fail,
            stageCounts = counts,
            dominantStage = dominant,
            averageForce = avgForce,
            boundaryHits = hits
        )
    }

    /** 指定工序占比：成功样本为零时记零，避免除零。 */
    fun shareOf(results: List<StepResult>, stage: PowderStage): Double {
        val successes = results.filter { it.ok }
        if (successes.isEmpty()) return 0.0
        return successes.count { it.stage == stage }.toDouble() / successes.size
    }

    /** 平均力度：失败条目力度可能非法，只对成功条目求均值。 */
    fun averageForce(results: List<StepResult>): Double {
        val successes = results.filter { it.ok }
        if (successes.isEmpty()) return 0.0
        return successes.map { it.force }.average()
    }

    /** 边界命中次数：压在阶界上的判定往往需要复核力度归属，单独计数便于复盘。 */
    fun boundaryHitCount(results: List<StepResult>): Int =
        results.count { it.ok && it.boundaryHit }

    private fun shareOf(count: Int, total: Int): Double {
        if (total <= 0) return 0.0
        return count.toDouble() / total
    }
}

/** 工序计划统计：全程计划秒数、各阶计划时长、力度抬升均值。 */
data class StepPlanStats(
    val totalPlannedSec: Int,
    val perStageSeconds: Map<PowderStage, Int>,
    val averageRamp: Double
)

/** 计划统计器：排程口径与 Host 共用 StepMath，不另设时长表。 */
class PressPowderStepPlan {

    private val host = PressPowderStepHost()

    fun summarize(): StepPlanStats {
        val schedule = host.schedule()
        val perStage = schedule.associate { it.stage to it.durationSec }
        val ramp = PowderStage.entries.map { StepMath.rampFrom(it) }.average()
        return StepPlanStats(
            totalPlannedSec = schedule.sumOf { it.durationSec },
            perStageSeconds = perStage,
            averageRamp = ramp
        )
    }

    /** 指定阶计划时长：排程缺失记零。 */
    fun plannedSeconds(stage: PowderStage): Int =
        StepMath.durationOf(stage)

    /** 累计用时查询：返回到某阶为止的累计秒数。 */
    fun cumulativeSeconds(stage: PowderStage): Int =
        host.schedule().firstOrNull { it.stage == stage }?.cumulativeSec ?: 0

    /** 工序回流条数：顺序校验不通过的序列数，复盘操作是否跳阶。 */
    fun sequenceViolations(sequences: List<List<Int>>): Int =
        sequences.count { !StepMath.sequenceValid(it) }

    /** 各阶平均计划时长：排程表内时长均值，供判断整体节奏松紧。 */
    fun averagePlannedStageSec(): Double =
        StepMath.schedule().map { it.durationSec }.average()
}
