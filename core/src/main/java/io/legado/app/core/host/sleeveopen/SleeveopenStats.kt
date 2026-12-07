package io.legado.app.core.host.sleeveopen

/**
 * 开口匹配统计只读快照。
 * 为什么独立：埋点只关心落在哪一态，不关心文案；
 * 适用条件：每次 [SleeveopenHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 余量充足；degradedCount 套口过窄；
 * emptyCount 书厚为零；failedCount 尺寸为负或非法。
 */
data class SleeveopenStats(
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

        fun stateOf(result: SleeveopenResult): String = when (result) {
            is SleeveopenResult.Ready -> STATE_READY
            is SleeveopenResult.Degraded -> STATE_DEGRADED
            is SleeveopenResult.Empty -> STATE_EMPTY
            is SleeveopenResult.Failed -> STATE_FAILED
        }

        fun of(result: SleeveopenResult): SleeveopenStats = when (result) {
            is SleeveopenResult.Ready -> SleeveopenStats(readyCount = 1)
            is SleeveopenResult.Degraded -> SleeveopenStats(degradedCount = 1)
            is SleeveopenResult.Empty -> SleeveopenStats(emptyCount = 1)
            is SleeveopenResult.Failed -> SleeveopenStats(failedCount = 1)
        }

        fun merge(a: SleeveopenStats, b: SleeveopenStats): SleeveopenStats = SleeveopenStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
