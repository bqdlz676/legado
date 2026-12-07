package io.legado.app.core.host.bmkgap

/**
 * 让位几何统计只读快照（为什么独立：观测只要增量，不参与几何判定；
 * 适用条件：每次 [BmkgapHost.resolve] 结果交给壳层时调一次 [of]）。
 *
 * 口径：readyCount 正常几何；degradedCount 内容不足一屏；emptyCount 无项；
 * failedCount 尺寸或间距非法；scrollTotal 累计需要滚动的像素（取绝对值）。
 */
data class BmkgapStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val scrollTotal: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: BmkgapResult): String = when (result) {
            is BmkgapResult.Ready -> STATE_READY
            is BmkgapResult.Degraded -> STATE_DEGRADED
            is BmkgapResult.Empty -> STATE_EMPTY
            is BmkgapResult.Failed -> STATE_FAILED
        }

        fun of(result: BmkgapResult): BmkgapStats = when (result) {
            is BmkgapResult.Ready -> {
                val amount = if (result.scrollBy < 0) -result.scrollBy else result.scrollBy
                BmkgapStats(readyCount = 1, scrollTotal = amount)
            }

            is BmkgapResult.Degraded -> BmkgapStats(degradedCount = 1)
            is BmkgapResult.Empty -> BmkgapStats(emptyCount = 1)
            is BmkgapResult.Failed -> BmkgapStats(failedCount = 1)
        }

        fun merge(a: BmkgapStats, b: BmkgapStats): BmkgapStats = BmkgapStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            scrollTotal = a.scrollTotal + b.scrollTotal
        )
    }
}
