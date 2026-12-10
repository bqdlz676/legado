package io.legado.app.core.host.seedbedstep

/** 采制阶段统计快照：各阶批次计数、占比、临界批次计数与含水率极值。 */
data class StepStats(
    val sampleCount: Int,
    val okCount: Int,
    val failCount: Int,
    val okRatio: Double,
    val byStage: Map<Int, Int>,
    val stageRatio: Map<Int, Double>,
    val boundaryCount: Int,
    val avgMoisture: Double,
    val maxMoisture: Double,
    val minMoisture: Double,
    val failByCode: Map<Int, Int>,
) {
    /** 快照出口：统计件不暴露内部可变结构，调用方拿到的是只读视图。 */
    fun snapshot(): StepStats = this

    companion object {
        /** 空批次兜底：计数与占比均为确定零值，分阶表为空表。 */
        val Empty = StepStats(
            sampleCount = 0,
            okCount = 0,
            failCount = 0,
            okRatio = 0.0,
            byStage = emptyMap(),
            stageRatio = emptyMap(),
            boundaryCount = 0,
            avgMoisture = 0.0,
            maxMoisture = 0.0,
            minMoisture = 0.0,
            failByCode = emptyMap(),
        )
    }
}

/** 采制阶段统计宿主：纯聚合，只依赖本包状态类型，不跨包引用。 */
class SeedbedstepStats {

    /** 汇总一批判定状态；空列表直接返回 Empty，避免除零。 */
    fun summarize(results: List<StepState>): StepStats {
        if (results.isEmpty()) return StepStats.Empty
        val okList = results.filter { it.ok }
        val failList = results.filter { !it.ok }
        val tally = okList.groupingBy { it.stage?.code ?: 0 }.eachCount()
        val ratio = tally.mapValues { entry ->
            if (okList.isEmpty()) 0.0 else entry.value.toDouble() / okList.size
        }
        val boundaryCount = okList.count { it.boundary }
        val avgMoist = if (okList.isEmpty()) 0.0 else okList.map { it.moisture }.average()
        val maxMoist = if (okList.isEmpty()) 0.0 else okList.maxOf { it.moisture }
        val minMoist = if (okList.isEmpty()) 0.0 else okList.minOf { it.moisture }
        val failTally = failList.groupingBy { it.errorCode }.eachCount()
        val okRatio = if (results.isEmpty()) 0.0 else okList.size.toDouble() / results.size
        return StepStats(
            sampleCount = results.size,
            okCount = okList.size,
            failCount = failList.size,
            okRatio = okRatio,
            byStage = tally,
            stageRatio = ratio,
            boundaryCount = boundaryCount,
            avgMoisture = avgMoist,
            maxMoisture = maxMoist,
            minMoisture = minMoist,
            failByCode = failTally,
        )
    }

    /** 统计落在指定阶段的批次数；无成功批次时回落 0。 */
    fun countOfStage(results: List<StepState>, stage: BedStage): Int =
        results.count { it.ok && it.stage == stage }

    /** 取出指定阶段的全部批次 id；无则空表，保持确定返回。 */
    fun idsOfStage(results: List<StepState>, stage: BedStage): List<String> =
        results.filter { it.ok && it.stage == stage }.map { it.batchId }

    /** 合法批次占比；空列表回落 0.0，避免除零。 */
    fun validRatio(results: List<StepState>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.ok }.toDouble() / results.size
    }

    /** 指定阶段含水率极值：无该阶段批次时回落 (0.0, 0.0)，不抛异常。 */
    fun extremesOfStage(results: List<StepState>, stage: BedStage): Pair<Double, Double> {
        val list = results.filter { it.ok && it.stage == stage }
        if (list.isEmpty()) return 0.0 to 0.0
        return list.minOf { it.moisture } to list.maxOf { it.moisture }
    }

    /** 按阶段顺序生成汇总列表：零批次的阶段也保留，占比为零，保证五阶齐全。 */
    fun stageSummaries(results: List<StepState>): List<StageSummary> {
        val okList = results.filter { it.ok }
        return StageOrder.ordered.map { stage ->
            val count = okList.count { it.stage == stage }
            val ratio = if (okList.isEmpty()) 0.0 else count.toDouble() / okList.size
            StageSummary(stage, count, ratio)
        }
    }
}
