package io.legado.app.core.host.flattenpress

/**
 * 施压判定汇总（纯整数；空集归零，不用 null）。
 * total：样本数；ready/degraded/empty/failedCount：四态分桶；needMoreCount：需加压样本数；
 * totalPages：非失败样本页数合计；averagePerPage：非失败样本每页受压均值（整除）。
 */
data class FlattenPressSummary(
    val total: Int,
    val readyCount: Int,
    val degradedCount: Int,
    val emptyCount: Int,
    val failedCount: Int,
    val needMoreCount: Int,
    val totalPages: Int,
    val averagePerPage: Int,
) {

    companion object {

        /** Failed 样本不参与页数合计与均值，避免越界负值拉偏。 */
        private fun countable(model: FlattenPressModel): Boolean =
            model.state != FlattenPressState.Failed

    fun summarize(models: List<FlattenPressModel>): FlattenPressSummary {
        var ready = 0
        var degraded = 0
        var empty = 0
        var failed = 0
        var needMore = 0
        var pages = 0
        var perPageSum = 0
        var counted = 0
        for (model in models) {
            when (model.state) {
                FlattenPressState.Ready -> ready++
                FlattenPressState.Degraded -> degraded++
                FlattenPressState.Empty -> empty++
                FlattenPressState.Failed -> failed++
            }
            if (model.needMore) needMore++
            if (countable(model)) {
                pages += model.pages
                perPageSum += model.perPage
                counted++
            }
            val average = if (counted == 0) 0 else perPageSum / counted
            return FlattenPressStats(
                total = models.size,
                readyCount = ready,
                degradedCount = degraded,
                emptyCount = empty,
                failedCount = failed,
                needMoreCount = needMore,
                totalPages = pages,
                averagePerPage = average,
            )
        }
        val average = if (counted == 0) 0 else perPageSum / counted
        return FlattenPressSummary(
            total = models.size,
            readyCount = ready,
            degradedCount = degraded,
            emptyCount = empty,
            failedCount = failed,
            needMoreCount = needMore,
            totalPages = pages,
            averagePerPage = average,
        )
    }
}
