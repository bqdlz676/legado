package io.legado.app.core.host.glazeinjectstep

/**
 * 分阶批量统计。
 * 按五道工序阶计数与占比，另记边界命中数、平均厚度、平均进度、跃迁次数与升降阶方向。
 */
data class StepStats(
    val validCount: Int,
    val invalidCount: Int,
    val boundaryHitCount: Int,
    val avgThickness: Double,
    val avgProgress: Double,
    val avgDistanceToNext: Double,
    val avgBandMidpoint: Double,
    val transitionCount: Int,
    val riseCount: Int,
    val fallCount: Int,
    val greenCount: Int,
    val finishedCount: Int,
    val stageCounts: Map<Int, Int>,
    val stageRatios: Map<Int, Double>,
    val stageAvgThickness: Map<Int, Double>
) {
    companion object {
        /** 空批次兜底：各阶计数为零，避免空列表取均值得到 NaN。 */
        fun empty(): StepStats = StepStats(
            validCount = 0,
            invalidCount = 0,
            boundaryHitCount = 0,
            avgThickness = 0.0,
            avgProgress = 0.0,
            avgDistanceToNext = 0.0,
            avgBandMidpoint = 0.0,
            transitionCount = 0,
            riseCount = 0,
            fallCount = 0,
            greenCount = 0,
            finishedCount = 0,
            stageCounts = emptyMap(),
            stageRatios = emptyMap(),
            stageAvgThickness = emptyMap()
        )

        /**
         * 汇总一批分阶结果。
         * 非法条目只计入 invalidCount，不进入厚度均值、进度均值与阶计数。
         * 跃迁方向由 [transitions] 结果统计：升阶计入 riseCount，降阶计入 fallCount。
         */
        fun compute(
            results: List<StepResult>,
            transitions: List<StageTransition>
        ): StepStats {
            val valid = results.filter { it.valid }
            if (valid.isEmpty()) {
                return empty().copy(
                    invalidCount = results.size,
                    transitionCount = transitions.size,
                    riseCount = transitions.count { it.direction == "升阶" },
                    fallCount = transitions.count { it.direction == "降阶" }
                )
            }
            val counts = valid.groupingBy { it.stageIndex }.eachCount()
            val avgThickness = valid.map { it.thickness }.average()
            val avgProgress = valid.map { it.progress }.average()
            val finiteDistances = valid.filter { it.distanceToNext.isFinite() }
            val avgDistanceToNext = if (finiteDistances.isEmpty()) {
                0.0
            } else {
                finiteDistances.map { it.distanceToNext }.average()
            }
            val avgBandMidpoint = valid.map { it.bandMidpoint }.average()
            val boundaryHits = valid.count { it.boundaryHit }
            val ratios = counts.mapValues { (_, c) -> c.toDouble() / valid.size }
            val avgByStage = valid.groupBy { it.stageIndex }
                .mapValues { (_, items) -> items.map { it.thickness }.average() }
            val greenCount = valid.count { it.stageIndex == GlazeStage.GREEN_BODY.index }
            val finishedCount = valid.count { it.stageIndex == GlazeStage.FINISHED.index }
            return StepStats(
                validCount = valid.size,
                invalidCount = results.size - valid.size,
                boundaryHitCount = boundaryHits,
                avgThickness = avgThickness,
                avgProgress = avgProgress,
                avgDistanceToNext = avgDistanceToNext,
                avgBandMidpoint = avgBandMidpoint,
                transitionCount = transitions.size,
                riseCount = transitions.count { it.direction == "升阶" },
                fallCount = transitions.count { it.direction == "降阶" },
                greenCount = greenCount,
                finishedCount = finishedCount,
                stageCounts = counts,
                stageRatios = ratios,
                stageAvgThickness = avgByStage
            )
        }
    }
}
