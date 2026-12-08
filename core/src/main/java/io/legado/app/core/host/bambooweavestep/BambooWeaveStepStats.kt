package io.legado.app.core.host.bambooweavestep

/**
 * 分阶批次汇总：统计各工序落阶数量与主导体工序。
 * 空批次给出零值确定对象，不抛异常。
 */
data class BambooWeaveStepStatsSnapshot(
    val total: Int,
    val unknownCount: Int,
    val perStage: Map<WeaveStage, Int>,
    val dominant: WeaveStage,
    val dominantCount: Int,
    val forwardCount: Int,
    val backwardCount: Int,
    val avgStageIndex: Double
)

object BambooWeaveStepStats {

    // 按工序枚举归堆：LinkedHashMap 保持枚举声明顺序，便于报表逐道工序读下来。
    private fun tally(results: List<BambooWeaveStepResult>): Map<WeaveStage, Int> {
        val bucket = LinkedHashMap<WeaveStage, Int>()
        for (stage in WeaveStage.values()) {
            bucket[stage] = 0
        }
        for (r in results) {
            bucket[r.stage] = (bucket[r.stage] ?: 0) + 1
        }
        return bucket
    }

    /**
     * 汇总一批分阶结果。
     * 主导工序=计数最多的工序；平手时按枚举顺序取先出现者，保证同一批次重复汇总结果一致。
     * 空批次：主导记 UNKNOWN、计数 0，不做除零与取最大值。
     */
    fun summarize(results: List<BambooWeaveStepResult>): BambooWeaveStepStatsSnapshot {
        val total = results.size
        val perStage = tally(results)
        val unknownCount = perStage[WeaveStage.UNKNOWN] ?: 0

        val dominant: WeaveStage
        val dominantCount: Int
        if (total == 0) {
            dominant = WeaveStage.UNKNOWN
            dominantCount = 0
        } else {
            // maxByOrNull 在空表上返回 null；上面已判空，此处安全取第一个最大值。
            val top = WeaveStage.values()
                .filter { it != WeaveStage.UNKNOWN }
                .maxByOrNull { perStage[it] ?: 0 }
            dominant = top ?: WeaveStage.UNKNOWN
            dominantCount = perStage[dominant] ?: 0
        }

        // 流转体检：顺次与回跳分别计数；回跳多说明工序反复，需复盘收口与起帮衔接。
        val transitions = BambooWeaveStepHost.sequenceCheck(results)
        val forwardCount = transitions.count { it.forward }
        val backwardCount = transitions.count { it.backward }

        // 平均阶号：只统计非未知样本；空表记 0，避免除零。
        val valid = results.filter { it.stage != WeaveStage.UNKNOWN }
        val avgStageIndex = if (valid.isEmpty()) 0.0 else {
            valid.sumOf { it.stage.index.toDouble() } / valid.size
        }
        return BambooWeaveStepStatsSnapshot(
            total = total,
            unknownCount = unknownCount,
            perStage = perStage,
            dominant = dominant,
            dominantCount = dominantCount,
            forwardCount = forwardCount,
            backwardCount = backwardCount,
            avgStageIndex = avgStageIndex
        )
    }

    // 指定工序的落阶占比：该阶条数/总条数；空批次记 0，避免除零。
    fun ratioOf(results: List<BambooWeaveStepResult>, stage: WeaveStage): Double {
        if (results.isEmpty()) return 0.0
        val count = results.count { it.stage == stage }
        return count.toDouble() / results.size
    }

    // 批次参考工时（分钟）：按各阶注记工时累加；UNKNOWN 不计工时。
    fun totalLaborMin(results: List<BambooWeaveStepResult>): Int =
        results.sumOf { BambooWeaveStepHost.hintOf(it.stage).laborMin }

    // 临界样本数：高度贴边即将转阶的条数，供排产提前备下一阶用料。
    fun adjacentCount(results: List<BambooWeaveStepResult>, heights: List<Double>): Int {
        if (results.size != heights.size) return 0
        return heights.count { BambooWeaveStepHost.detailOf(it).atBoundary }
    }
}
