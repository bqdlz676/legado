package io.legado.app.core.host.mirrorboxstep

/**
 * 落阶画像统计：只汇总已落结果，不改写单条模型。
 * 适用条件：上层需要看一批妆容各阶分布、主落阶、平均序号、临界命中与越界归因时调用。
 */
data class MirrorboxstepStats(
    val total: Int,
    val ready: Int,
    val failed: Int,
    val stepCounts: Map<MirrorboxStep, Int>,
    val topStep: MirrorboxStep?,
    val avgIndex: Double,
    val boundaryHits: Int,
    val boundaryRatio: Double,
    val invalidCodes: Map<MirrorboxstepCode, Int>,
    val healthy: Boolean
) {
    companion object {
        /** 空画像：无数据时直接持有，不出 null。 */
        val Empty = MirrorboxstepStats(
            total = 0,
            ready = 0,
            failed = 0,
            stepCounts = emptyMap(),
            topStep = null,
            avgIndex = 0.0,
            boundaryHits = 0,
            boundaryRatio = 0.0,
            invalidCodes = emptyMap(),
            healthy = false
        )

        /**
         * 由一批落阶结果汇总画像。
         * 阶次计数只收 Ready 条；失败条目的占位素阶不计入分布，避免污染阶次占比。
         * topStep 取 Ready 中计数最高的一阶，并列时按序号低者在前，结果可复现。
         */
        fun snapshot(models: List<MirrorboxstepModel>): MirrorboxstepStats {
            if (models.isEmpty()) {
                return Empty
            }
            val readyList = models.filter { it.stage == MirrorboxstepStage.Ready }
            val failedList = models.filter { it.stage == MirrorboxstepStage.Failed }
            val stepCounts = readyList.groupingBy { it.step }.eachCount()
            val topStep = stepCounts.entries
                .sortedWith(compareByDescending<Map.Entry<MirrorboxStep, Int>> { it.value }.thenBy { it.key.index })
                .firstOrNull()?.key
            val avgIndex = if (readyList.isEmpty()) 0.0 else readyList.map { it.index }.average()
            val hits = readyList.count { it.boundaryHit }
            val boundaryRatio = if (readyList.isEmpty()) 0.0 else hits.toDouble() / readyList.size
            val invalidCodes = failedList.groupingBy { it.code }.eachCount()
            return MirrorboxstepStats(
                total = models.size,
                ready = readyList.size,
                failed = failedList.size,
                stepCounts = stepCounts,
                topStep = topStep,
                avgIndex = avgIndex,
                boundaryHits = hits,
                boundaryRatio = boundaryRatio,
                invalidCodes = invalidCodes,
                healthy = readyList.isNotEmpty() && failedList.isEmpty()
            )
        }
    }
}
