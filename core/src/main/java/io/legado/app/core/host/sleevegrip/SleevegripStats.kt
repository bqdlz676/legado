package io.legado.app.core.host.sleevegrip

/**
 * 束带夹紧统计只读快照。
 * 为什么独立：埋点只关心落在哪一态，不关心文案；
 * 适用条件：每次 [SleevegripHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 张力安全；degradedCount 压变形；
 * emptyCount 页数为零；failedCount 张力越界或页数为负。
 */
data class SleevegripStats(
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

        fun stateOf(result: SleevegripResult): String = when (result) {
            is SleevegripResult.Ready -> STATE_READY
            is SleevegripResult.Degraded -> STATE_DEGRADED
            is SleevegripResult.Empty -> STATE_EMPTY
            is SleevegripResult.Failed -> STATE_FAILED
        }

        fun of(result: SleevegripResult): SleevegripStats = when (result) {
            is SleevegripResult.Ready -> SleevegripStats(readyCount = 1)
            is SleevegripResult.Degraded -> SleevegripStats(degradedCount = 1)
            is SleevegripResult.Empty -> SleevegripStats(emptyCount = 1)
            is SleevegripResult.Failed -> SleevegripStats(failedCount = 1)
        }

        fun merge(a: SleevegripStats, b: SleevegripStats): SleevegripStats = SleevegripStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
