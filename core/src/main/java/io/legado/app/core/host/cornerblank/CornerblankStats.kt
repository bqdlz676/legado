package io.legado.app.core.host.cornerblank

/**
 * 书角空态统计只读快照。
 * 为什么独立：埋点只关心落在哪一空态，不关心文案；
 * 适用条件：每次 [CornerblankHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 三项齐备；degradedCount 边长余量不足；
 * emptyCount 边长/厚度/页宽空态；failedCount 输入为负。
 */
data class CornerblankStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: CornerblankResult): String = when (result) {
            is CornerblankResult.Ready -> STATE_READY
            is CornerblankResult.Degraded -> STATE_DEGRADED
            is CornerblankResult.Empty -> STATE_EMPTY
            is CornerblankResult.Failed -> STATE_FAILED
        }

        fun of(result: CornerblankResult): CornerblankStats = when (result) {
            is CornerblankResult.Ready -> CornerblankStats(readyCount = 1)
            is CornerblankResult.Degraded -> CornerblankStats(degradedCount = 1)
            is CornerblankResult.Empty -> CornerblankStats(emptyCount = 1)
            is CornerblankResult.Failed -> CornerblankStats(failedCount = 1)
        }

        fun merge(a: CornerblankStats, b: CornerblankStats): CornerblankStats = CornerblankStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
