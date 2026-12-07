package io.legado.app.core.host.weftinsertstep

/**
 * 分阶批次统计。
 *
 * 统计层独立于落阶入口：Host 负责单条判定，Stats 负责整批分布与主阶。
 * 空批次返回零值外壳，主阶占位为 [StepStage.SHANGJI]，不抛异常、不放 null。
 */

/** 批次分阶汇总量 */
data class StepStats(
    val count: Int,
    val perStage: Map<StepStage, Int>,
    val dominant: StepStage,
    val avgDensity: Double,
    val onBoundaryCount: Int,
    val validCount: Int
)

class WeftInsertStepStats {

    /**
     * 汇总一批落阶结果。
     * 只统计 code = OK 的条目；失败条目计入 count 但不进分布，避免脏值拉偏主阶。
     */
    fun summarize(outcomes: List<StepOutcome>): StepStats {
        if (outcomes.isEmpty()) {
            return emptyStats()
        }
        val perStage = mutableMapOf<StepStage, Int>()
        var densitySum = 0.0
        var validCount = 0
        var boundaryCount = 0

        for (outcome in outcomes) {
            if (outcome.code != StepCode.OK) continue
            val result = outcome.result
            perStage[result.stage] = (perStage[result.stage] ?: 0) + 1
            densitySum += result.density
            validCount += 1
            if (result.onBoundary()) boundaryCount += 1
        }

        val dominant = perStage.maxByOrNull { it.value }?.key ?: StepStage.SHANGJI
        val avg = if (validCount > 0) densitySum / validCount else 0.0
        return StepStats(
            count = outcomes.size,
            perStage = perStage.toMap(),
            dominant = dominant,
            avgDensity = avg,
            onBoundaryCount = boundaryCount,
            validCount = validCount
        )
    }

    /** 某一阶的条目数；空批次或未出现记 0 */
    fun countOf(stats: StepStats, stage: StepStage): Int =
        stats.perStage[stage] ?: 0

    /** 某一阶占有效条目的比例（0–1）；无有效条目记 0 */
    fun ratioOf(stats: StepStats, stage: StepStage): Double {
        if (stats.validCount == 0) return 0.0
        return (countOf(stats, stage)).toDouble() / stats.validCount
    }

    /** 批次里最高阶的条目数，用于判断整批是否偏密 */
    fun highestStageCount(stats: StepStats): Int =
        countOf(stats, StepStage.JUANQU)

    /** 边界命中条目占有效条目比例；无有效条目记 0 */
    fun boundaryRatio(stats: StepStats): Double {
        if (stats.validCount == 0) return 0.0
        return stats.onBoundaryCount.toDouble() / stats.validCount
    }

    /** 批次中出现过的最低阶；空批次占位为上机档 */
    fun lowestStagePresent(stats: StepStats): StepStage =
        stats.perStage.keys.minByOrNull { it.index } ?: StepStage.SHANGJI

    /** 批次中出现过的最高阶；空批次占位为上机档 */
    fun highestStagePresent(stats: StepStats): StepStage =
        stats.perStage.keys.maxByOrNull { it.index } ?: StepStage.SHANGJI

    /** 某一阶条目的平均纬密；该阶无条目记 0 */
    fun avgDensityOfStage(stats: StepStats, stage: StepStage, outcomes: List<StepOutcome>): Double {
        val stageDensities = outcomes.filter {
            it.code == StepCode.OK && it.result.stage == stage
        }.map { it.result.density }
        if (stageDensities.isEmpty()) return 0.0
        return stageDensities.sum() / stageDensities.size
    }

    /** 未压边界的条目数；供判断批次是否集中在分界附近 */
    fun offBoundaryCount(stats: StepStats): Int =
        stats.validCount - stats.onBoundaryCount

    /** 批次阶序跨度：最高阶减最低阶的档数差；空批次记 0 */
    fun stageSpread(stats: StepStats): Int {
        if (stats.perStage.isEmpty()) return 0
        return highestStagePresent(stats).index - lowestStagePresent(stats).index
    }

    /** 密纬阶（打纬、卷取）条目合计 */
    fun denseStageCount(stats: StepStats): Int =
        countOf(stats, StepStage.DAWEL) + countOf(stats, StepStage.JUANQU)

    /** 疏纬阶（上机、开口）条目合计 */
    fun looseStageCount(stats: StepStats): Int =
        countOf(stats, StepStage.SHANGJI) + countOf(stats, StepStage.KAIKOU)

    /** 出现过的阶段中文名列表，按工艺流程顺序排列 */
    fun presentStageLabels(stats: StepStats): List<String> =
        STEP_ORDER.filter { stats.perStage.containsKey(it) }.map { it.label }

    /** 合法条目占批次比例；空批次记 0 */
    fun validRatio(stats: StepStats): Double {
        if (stats.count == 0) return 0.0
        return stats.validCount.toDouble() / stats.count
    }

    /** 批次平均纬密与主阶负荷是否一致（主阶为密纬阶时均值偏高）的参考标记 */
    fun dominantIsDense(stats: StepStats): Boolean = stats.dominant.isDense()

    /** 疏纬阶条目占有效条目比例；无有效条目记 0 */
    fun looseRatio(stats: StepStats): Double {
        if (stats.validCount == 0) return 0.0
        return looseStageCount(stats).toDouble() / stats.validCount
    }

    private fun emptyStats(): StepStats = StepStats(
        count = 0,
        perStage = emptyMap(),
        dominant = StepStage.SHANGJI,
        avgDensity = 0.0,
        onBoundaryCount = 0,
        validCount = 0
    )
}
