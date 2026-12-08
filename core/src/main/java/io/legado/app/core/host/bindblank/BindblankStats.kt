package io.legado.app.core.host.bindblank

/**
 * 装订空态统计只读快照。
 * 为什么独立：埋点只关心落在哪一空态，不关心文案；
 * 适用条件：每次 [BindblankHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 正常装配；degradedCount 帖厚建议拆帖；
 * emptyCount 帖数或页数为零；failedCount 线径非法或负值。
 */
data class BindblankStats(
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

        fun stateOf(result: BindblankResult): String = when (result) {
            is BindblankResult.Ready -> STATE_READY
            is BindblankResult.Degraded -> STATE_DEGRADED
            is BindblankResult.Empty -> STATE_EMPTY
            is BindblankResult.Failed -> STATE_FAILED
        }

        fun of(result: BindblankResult): BindblankStats = when (result) {
            is BindblankResult.Ready -> BindblankStats(readyCount = 1)
            is BindblankResult.Degraded -> BindblankStats(degradedCount = 1)
            is BindblankResult.Empty -> BindblankStats(emptyCount = 1)
            is BindblankResult.Failed -> BindblankStats(failedCount = 1)
        }

        fun merge(a: BindblankStats, b: BindblankStats): BindblankStats = BindblankStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
