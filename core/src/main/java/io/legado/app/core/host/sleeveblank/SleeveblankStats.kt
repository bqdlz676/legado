package io.legado.app.core.host.sleeveblank

/**
 * 空态诊断统计只读快照。
 * 为什么独立：埋点只关心落在哪一空态，不关心文案；
 * 适用条件：每次 [SleeveblankHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 三项有效；degradedCount 套长为零；
 * emptyCount 开口或书高为零；failedCount 套长非法或尺寸为负。
 */
data class SleeveblankStats(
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

        fun stateOf(result: SleeveblankResult): String = when (result) {
            is SleeveblankResult.Ready -> STATE_READY
            is SleeveblankResult.Degraded -> STATE_DEGRADED
            is SleeveblankResult.Empty -> STATE_EMPTY
            is SleeveblankResult.Failed -> STATE_FAILED
        }

        fun of(result: SleeveblankResult): SleeveblankStats = when (result) {
            is SleeveblankResult.Ready -> SleeveblankStats(readyCount = 1)
            is SleeveblankResult.Degraded -> SleeveblankStats(degradedCount = 1)
            is SleeveblankResult.Empty -> SleeveblankStats(emptyCount = 1)
            is SleeveblankResult.Failed -> SleeveblankStats(failedCount = 1)
        }

        fun merge(a: SleeveblankStats, b: SleeveblankStats): SleeveblankStats = SleeveblankStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
