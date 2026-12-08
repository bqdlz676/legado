package io.legado.app.core.host.heatblank

/**
 * 空态分类的汇总统计（纯整数；空集归零，不用 null）。
 */
data class HeatBlankStatsSummary(
    val total: Int,
    val noneCount: Int,
    val noDataCount: Int,
    val allZeroCount: Int,
    val targetZeroCount: Int,
    val blankCount: Int,
    val blankRate: Int,
)

/** 对 [HeatBlankModel] 列表做空态分桶与空态占比汇总。 */
class HeatBlankStats {

    /** 是否属于三种空态之一；None 不计空态。 */
    fun isBlank(kind: HeatBlankKind): Boolean = kind != HeatBlankKind.None

    fun summarize(models: List<HeatBlankModel>): HeatBlankStatsSummary {
        var none = 0
        var noData = 0
        var allZero = 0
        var targetZero = 0
        for (model in models) {
            when (model.kind) {
                HeatBlankKind.None -> none++
                HeatBlankKind.NoData -> noData++
                HeatBlankKind.AllZero -> allZero++
                HeatBlankKind.TargetZero -> targetZero++
            }
        }
        val blank = noData + allZero + targetZero
        val rate = if (models.isEmpty()) 0 else blank * 100 / models.size
        return HeatBlankStatsSummary(
            total = models.size,
            noneCount = none,
            noDataCount = noData,
            allZeroCount = allZero,
            targetZeroCount = targetZero,
            blankCount = blank,
            blankRate = rate,
        )
    }
}
