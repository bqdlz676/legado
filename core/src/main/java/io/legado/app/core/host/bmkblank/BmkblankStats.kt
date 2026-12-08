package io.legado.app.core.host.bmkblank

/**
 * 空态装配统计只读快照（为什么独立：埋点只关心出现了哪类空态，
 * 不关心文案内容；适用条件：每次 [BmkblankHost.assemble] 调一次 [of]）。
 *
 * 口径：loadingCount 加载中空态；emptyCount 真无书签；nomatchCount 筛选无命中；
 * notBlankCount 不该显示空态；failedCount 入参非法；degradedCount 缺插画降级。
 */
data class BmkblankStats(
    val loadingCount: Int = 0,
    val emptyCount: Int = 0,
    val nomatchCount: Int = 0,
    val notBlankCount: Int = 0,
    val failedCount: Int = 0,
    val degradedCount: Int = 0
) {
    val total: Int
        get() = loadingCount + emptyCount + nomatchCount + notBlankCount + failedCount + degradedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: BmkblankResult): String = when (result) {
            is BmkblankResult.Ready -> STATE_READY
            is BmkblankResult.Degraded -> STATE_DEGRADED
            is BmkblankResult.Empty -> STATE_EMPTY
            is BmkblankResult.Failed -> STATE_FAILED
        }

        fun of(result: BmkblankResult): BmkblankStats = when (result) {
            is BmkblankResult.Ready -> when (result.illustration) {
                BmkblankKind.LOADING -> BmkblankStats(loadingCount = 1)
                BmkblankKind.NO_BOOKMARK -> BmkblankStats(emptyCount = 1)
                BmkblankKind.NO_MATCH -> BmkblankStats(nomatchCount = 1)
                else -> BmkblankStats(notBlankCount = 1)
            }

            is BmkblankResult.Degraded -> BmkblankStats(degradedCount = 1)
            is BmkblankResult.Empty -> BmkblankStats(notBlankCount = 1)
            is BmkblankResult.Failed -> BmkblankStats(failedCount = 1)
        }

        fun merge(a: BmkblankStats, b: BmkblankStats): BmkblankStats = BmkblankStats(
            loadingCount = a.loadingCount + b.loadingCount,
            emptyCount = a.emptyCount + b.emptyCount,
            nomatchCount = a.nomatchCount + b.nomatchCount,
            notBlankCount = a.notBlankCount + b.notBlankCount,
            failedCount = a.failedCount + b.failedCount,
            degradedCount = a.degradedCount + b.degradedCount
        )
    }
}
