package io.legado.app.core.host.millroundstep

/**
 * 分阶统计聚合：各阶命中条数、占比、齿深均值、主导阶与失败计数。
 *
 * 聚合只吃 Host 产出的 StepResult；失败结果不计入阶次分布与均值。
 * 空集合时返回确定性初值，不抛异常。
 */
data class StepStats(
    val total: Int,
    val success: Int,
    val errorCount: Int,
    val countsByStage: Map<Int, Int>,
    val ratiosByStage: Map<Int, Double>,
    val avgDepthMm: Double,
    val maxDepthMm: Double,
    val minDepthMm: Double,
    val dominantStageIndex: Int?
)

/** 流式聚合器：按阶次序号累计计数、齿深和与极值。 */
class StepStatsAggregator {

    private var total = 0
    private var success = 0
    private var depthSum = 0.0
    private var depthMax = Double.NEGATIVE_INFINITY
    private var depthMin = Double.POSITIVE_INFINITY
    private val counts = mutableMapOf<Int, Int>()
    private val depthSumByStage = mutableMapOf<Int, Double>()

    /** 并入一条分阶结果；失败结果只计入总数与错误数。 */
    fun add(result: StepResult) {
        total += 1
        val stage = result.stage
        if (result.code == StepError.OK && stage != null) {
            success += 1
            depthSum += result.depthMm
            depthMax = maxOf(depthMax, result.depthMm)
            depthMin = minOf(depthMin, result.depthMm)
            counts[stage.index] = (counts[stage.index] ?: 0) + 1
            val prev = depthSumByStage[stage.index] ?: 0.0
            depthSumByStage[stage.index] = prev + result.depthMm
        }
    }

    /** 批量并入，等价于逐条 add。 */
    fun addAll(results: List<StepResult>) {
        results.forEach { add(it) }
    }

    /** 汇总当前状态；无成功样本时均值与极值归零，主导阶为 null。 */
    fun summarize(): StepStats {
        val error = total - success
        if (success == 0) {
            return StepStats(
                total = total,
                success = 0,
                errorCount = error,
                countsByStage = emptyMap(),
                ratiosByStage = emptyMap(),
                avgDepthMm = 0.0,
                maxDepthMm = 0.0,
                minDepthMm = 0.0,
                dominantStageIndex = null
            )
        }
        val ratios = counts.mapValues { entry -> entry.value.toDouble() / success }
        val dominant = counts.maxByOrNull { it.value }?.key
        return StepStats(
            total = total,
            success = success,
            errorCount = error,
            countsByStage = counts.toMap(),
            ratiosByStage = ratios,
            avgDepthMm = depthSum / success,
            maxDepthMm = depthMax,
            minDepthMm = depthMin,
            dominantStageIndex = dominant
        )
    }

    /** 指定阶次命中条数；未命中返回 0。 */
    fun countOf(stage: StepStage): Int = counts[stage.index] ?: 0

    /** 指定阶次齿深均值；该阶无样本返回 0。 */
    fun avgDepthOf(stage: StepStage): Double {
        val count = counts[stage.index] ?: return 0.0
        val sum = depthSumByStage[stage.index] ?: return 0.0
        return sum / count
    }

    /** 失败条目占比；总数为 0 时返回 0，避免除零。 */
    fun errorRatio(): Double {
        if (total == 0) return 0.0
        return (total - success).toDouble() / total
    }

    /** 按阶次序号升序返回命中条数，便于逐阶对照工序进度。 */
    fun orderedCounts(): List<Pair<Int, Int>> =
        counts.toSortedMap().map { it.key to it.value }

    /** 指定阶次是否有样本命中。 */
    fun hasStage(stage: StepStage): Boolean = countOf(stage) > 0
}
