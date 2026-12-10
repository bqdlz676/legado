package io.legado.app.core.host.flattenblank

/**
 * 空态分类汇总（纯整数；空集归零，不用 null）。
 * total：样本数；tempZero/pagesZero/pressureIllegal/noneCount：分类分桶；
 * blankCount：三种空态合计；blankRate：空态占比（整除百分比）。
 */
data class FlattenBlankStatsSnapshot(
    val total: Int,
    val tempZeroCount: Int,
    val pagesZeroCount: Int,
    val pressureIllegalCount: Int,
    val noneCount: Int,
    val blankCount: Int,
    val blankRate: Int,
) {

    companion object {

        /** None 不计空态；其余三类均计入。 */
        fun isBlank(kind: FlattenBlankKind): Boolean = kind != FlattenBlankKind.None

    fun summarize(models: List<FlattenBlankModel>): FlattenBlankStatsSnapshot {
        var tempZero = 0
        var pagesZero = 0
        var illegal = 0
        var none = 0
        for (model in models) {
            when (model.kind) {
                FlattenBlankKind.TempZero -> tempZero++
                FlattenBlankKind.PagesZero -> pagesZero++
                FlattenBlankKind.PressureIllegal -> illegal++
                FlattenBlankKind.None -> none++
            }
            val blank = tempZero + pagesZero + illegal
            val rate = if (models.isEmpty()) 0 else blank * 100 / models.size
            return FlattenBlankStats(
                total = models.size,
                tempZeroCount = tempZero,
                pagesZeroCount = pagesZero,
                pressureIllegalCount = illegal,
                noneCount = none,
                blankCount = blank,
                blankRate = rate,
            )
        }
        val blank = tempZero + pagesZero + illegal
        val rate = if (models.isEmpty()) 0 else blank * 100 / models.size
        return FlattenBlankStatsSnapshot(
            total = models.size,
            tempZeroCount = tempZero,
            pagesZeroCount = pagesZero,
            pressureIllegalCount = illegal,
            noneCount = none,
            blankCount = blank,
            blankRate = rate,
        )
    }
}
