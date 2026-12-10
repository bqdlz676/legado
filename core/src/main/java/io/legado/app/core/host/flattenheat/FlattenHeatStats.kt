package io.legado.app.core.host.flattenheat

/**
 * 温度判定汇总（纯整数；空集归零，不用 null）。
 * total：样本数；ready/degraded/empty/failedCount：四态分桶；scorchedCount：焦黄样本数；
 * averageTemp：非失败样本均温（整除）；maxTemp：非失败样本最高温。
 */
data class FlattenHeatSummary(
    val total: Int,
    val readyCount: Int,
    val degradedCount: Int,
    val emptyCount: Int,
    val failedCount: Int,
    val scorchedCount: Int,
    val averageTemp: Int,
    val maxTemp: Int,
) {

    companion object {

        /** 焦黄样本计入风险数。 */
        fun isScorched(model: FlattenHeatModel): Boolean = model.scorched

        /** Failed 样本不参与均温与最高温统计，避免越界负值拉偏。 */
        private fun countable(model: FlattenHeatModel): Boolean =
            model.state != FlattenHeatState.Failed

    fun summarize(models: List<FlattenHeatModel>): FlattenHeatSummary {
        var ready = 0
        var degraded = 0
        var empty = 0
        var failed = 0
        var scorched = 0
        var sum = 0
        var counted = 0
        var max = 0
        for (model in models) {
            when (model.state) {
                FlattenHeatState.Ready -> ready++
                FlattenHeatState.Degraded -> degraded++
                FlattenHeatState.Empty -> empty++
                FlattenHeatState.Failed -> failed++
            }
            if (model.scorched) scorched++
            if (countable(model)) {
                sum += model.temperature
                counted++
                if (model.temperature > max) max = model.temperature
            }
            val average = if (counted == 0) 0 else sum / counted
            return FlattenHeatStats(
                total = models.size,
                readyCount = ready,
                degradedCount = degraded,
                emptyCount = empty,
                failedCount = failed,
                scorchedCount = scorched,
                averageTemp = average,
                maxTemp = max,
            )
        }
        val average = if (counted == 0) 0 else sum / counted
        return FlattenHeatSummary(
            total = models.size,
            readyCount = ready,
            degradedCount = degraded,
            emptyCount = empty,
            failedCount = failed,
            scorchedCount = scorched,
            averageTemp = average,
            maxTemp = max,
        )
    }
}
