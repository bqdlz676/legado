package io.legado.app.core.host.barfitstep

/**
 * 分阶结果汇总（barfitstep）。
 * 统计各工序档的坯件分布与临界件数量，供排程看哪一档堆积。
 */

/**
 * 一批分阶结果的汇总注记。空批次计数为零、极值取零，确定非空。
 */
data class BarfitstepStepSummary(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    /** 阶位序号 → 件数。 */
    val stageCounts: Map<Int, Int>,
    /** 恰好落在边界值上的件数。 */
    val boundaryHitCount: Int,
    val minSpacing: Double,
    val maxSpacing: Double,
    /** 粗加工档件数。 */
    val coarseCount: Int,
    /** 细加工档件数。 */
    val fineCount: Int,
    /** 有效件平均阶位序号，越大越细。 */
    val avgStageCode: Double,
    val invalidByCode: Map<Int, Int>
)

/** 汇总计算器：纯函数，重复计算结果一致。 */
object BarfitstepStats {

    /** 汇总列表；空列表返回全零摘要，不抛异常、不除零。 */
    fun summarize(results: List<BarfitstepStepResult>): BarfitstepStepSummary {
        val valid = results.filter { it.valid }
        val invalid = results.filter { !it.valid }
        val stageCounts = valid.groupingBy { it.stageCode }.eachCount()
        val boundaryHits = valid.count { it.boundaryHit }
        val minSpacing = valid.minOfOrNull { it.spacing } ?: 0.0
        val maxSpacing = valid.maxOfOrNull { it.spacing } ?: 0.0
        val coarseCount = valid.count { it.stageCode <= COARSE_STAGE_MAX }
        val fineCount = valid.count { it.stageCode >= FINE_STAGE_MIN }
        val avgStageCode = if (valid.isEmpty()) 0.0
        else valid.sumOf { it.stageCode.toDouble() } / valid.size
        val invalidByCode = invalid.groupingBy { it.errorCode }.eachCount()
        return BarfitstepStepSummary(
            total = results.size,
            validCount = valid.size,
            invalidCount = invalid.size,
            stageCounts = stageCounts,
            boundaryHitCount = boundaryHits,
            minSpacing = minSpacing,
            maxSpacing = maxSpacing,
            coarseCount = coarseCount,
            fineCount = fineCount,
            avgStageCode = avgStageCode,
            invalidByCode = invalidByCode
        )
    }

    /** 某一档工序的件数；档不存在记 0。 */
    fun countOfStage(summary: BarfitstepStepSummary, stageCode: Int): Int =
        summary.stageCounts[stageCode] ?: 0

    /** 临界件占比：边界命中数 / 有效件数；无有效件记 0。 */
    fun boundaryRate(summary: BarfitstepStepSummary): Double =
        if (summary.validCount == 0) 0.0 else summary.boundaryHitCount.toDouble() / summary.validCount

    /** 取出某一档的全部结果，供工序单独跟进。 */
    fun listOfStage(results: List<BarfitstepStepResult>, stageCode: Int): List<BarfitstepStepResult> =
        results.filter { it.valid && it.stageCode == stageCode }

    /** 粗档占比：粗档件 / 有效件；无有效件记 0。 */
    fun coarseRatio(summary: BarfitstepStepSummary): Double =
        if (summary.validCount == 0) 0.0 else summary.coarseCount.toDouble() / summary.validCount

    /** 细档占比：细档件 / 有效件；无有效件记 0。 */
    fun fineRatio(summary: BarfitstepStepSummary): Double =
        if (summary.validCount == 0) 0.0 else summary.fineCount.toDouble() / summary.validCount

    /** 条距跨度：最大条距减最小条距，看一批坯件规格是否齐整。 */
    fun spacingSpread(summary: BarfitstepStepSummary): Double =
        summary.maxSpacing - summary.minSpacing

    /** 只取粗档有效件。 */
    fun listCoarse(results: List<BarfitstepStepResult>): List<BarfitstepStepResult> =
        results.filter { it.valid && it.stageCode <= COARSE_STAGE_MAX }

    /** 只取细档有效件。 */
    fun listFine(results: List<BarfitstepStepResult>): List<BarfitstepStepResult> =
        results.filter { it.valid && it.stageCode >= FINE_STAGE_MIN }

    /** 有效件平均条距；空批记 0。 */
    fun averageSpacing(results: List<BarfitstepStepResult>): Double {
        val valid = results.filter { it.valid }
        return if (valid.isEmpty()) 0.0 else valid.sumOf { it.spacing } / valid.size
    }

    /** 只取临界件（恰在边界上），供排程重点复核。 */
    fun boundaryItems(results: List<BarfitstepStepResult>): List<BarfitstepStepResult> =
        results.filter { it.valid && it.boundaryHit }

    /** 粗细档配比差：细档占比减粗档占比，正为偏细、负为偏粗。 */
    fun coarseFineBalance(summary: BarfitstepStepSummary): Double =
        fineRatio(summary) - coarseRatio(summary)
}
