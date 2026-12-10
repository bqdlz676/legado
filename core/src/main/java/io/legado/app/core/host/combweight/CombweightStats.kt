package io.legado.app.core.host.combweight

/**
 * 排序画像统计：只汇总已落结果，不改写单条榜单。
 * 适用条件：上层需要看一批排序任务的平均分、榜首分数、用量贡献占比、并列条数与口径分布时调用。
 */
data class CombweightStats(
    val total: Int,
    val ready: Int,
    val failed: Int,
    val avgScore: Double,
    val top1Id: String,
    val top1Score: Double,
    val avgUsageContrib: Double,
    val tieCount: Int,
    val schemeCounts: Map<CombScheme, Int>,
    val healthy: Boolean
) {
    companion object {
        /** 空画像：无数据时直接持有，不出 null。 */
        val Empty = CombweightStats(
            total = 0,
            ready = 0,
            failed = 0,
            avgScore = 0.0,
            top1Id = "",
            top1Score = 0.0,
            avgUsageContrib = 0.0,
            tieCount = 0,
            schemeCounts = emptyMap(),
            healthy = false
        )

        /**
         * 由一批排序结果汇总画像。
         * 平均分取所有 Ready 条目分数均值；失败榜单为空，不参与均值。
         * tieCount 统计分数相同的条目对数之外的并列条数（同分组内超出首条的部分），
         * 供上层判断名次是否受 id 次序影响。
         */
        fun snapshot(models: List<CombweightModel>): CombweightStats {
            if (models.isEmpty()) {
                return Empty
            }
            val readyList = models.filter { it.stage == CombweightStage.Ready }
            val failedList = models.filter { it.stage == CombweightStage.Failed }
            val allItems = readyList.flatMap { it.items }
            val avgScore = if (allItems.isEmpty()) 0.0 else allItems.map { it.score }.average()
            val topItem = readyList.firstOrNull()?.topItems?.firstOrNull()
            val top1Id = topItem?.id ?: ""
            val top1Score = topItem?.score ?: 0.0
            val avgUsageContrib = if (allItems.isEmpty()) {
                0.0
            } else {
                allItems.map { it.usageContrib }.average()
            }
            val tieCount = allItems
                .groupingBy { it.score }
                .eachCount()
                .filterValues { it > 1 }
                .values
                .sumOf { it - 1 }
            val schemeCounts = readyList.groupingBy { it.scheme }.eachCount()
            return CombweightStats(
                total = models.size,
                ready = readyList.size,
                failed = failedList.size,
                avgScore = avgScore,
                top1Id = top1Id,
                top1Score = top1Score,
                avgUsageContrib = avgUsageContrib,
                tieCount = tieCount,
                schemeCounts = schemeCounts,
                healthy = readyList.isNotEmpty() && failedList.isEmpty()
            )
        }
    }
}
