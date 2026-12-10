package io.legado.app.core.host.flattensettle

/**
 * 冷却判定汇总（纯整数毫秒；空集归零，不用 null）。
 * total：样本数；ready/degraded/empty/failedCount：四态分桶；flippableCount：可翻样本数；
 * averageCooledMs：非失败样本平均已冷却毫秒（整除）；maxRemainMs：非失败样本最大剩余毫秒。
 */
data class FlattenSettleStatsSnapshot(
    val total: Int,
    val readyCount: Int,
    val degradedCount: Int,
    val emptyCount: Int,
    val failedCount: Int,
    val flippableCount: Int,
    val averageCooledMs: Long,
    val maxRemainMs: Long,
) {

    companion object {

        /** Failed 样本不参与均值与剩余最大值统计，避免负毫秒拉偏。 */
        private fun countable(model: FlattenSettleModel): Boolean =
            model.state != FlattenSettleState.Failed

    fun summarize(models: List<FlattenSettleModel>): FlattenSettleStatsSnapshot {
        var ready = 0
        var degraded = 0
        var empty = 0
        var failed = 0
        var flippable = 0
        var cooledSum = 0L
        var counted = 0
        var maxRemain = 0L
        for (model in models) {
            when (model.state) {
                FlattenSettleState.Ready -> ready++
                FlattenSettleState.Degraded -> degraded++
                FlattenSettleState.Empty -> empty++
                FlattenSettleState.Failed -> failed++
            }
            if (model.flippable) flippable++
            if (countable(model)) {
                cooledSum += model.cooledMs
                counted++
                if (model.remainMs > maxRemain) maxRemain = model.remainMs
            }
            val average = if (counted == 0) 0L else cooledSum / counted
            return FlattenSettleStats(
                total = models.size,
                readyCount = ready,
                degradedCount = degraded,
                emptyCount = empty,
                failedCount = failed,
                flippableCount = flippable,
                averageCooledMs = average,
                maxRemainMs = maxRemain,
            )
        }
        val average = if (counted == 0) 0L else cooledSum / counted
        return FlattenSettleStatsSnapshot(
            total = models.size,
            readyCount = ready,
            degradedCount = degraded,
            emptyCount = empty,
            failedCount = failed,
            flippableCount = flippable,
            averageCooledMs = average,
            maxRemainMs = maxRemain,
        )
    }
}
