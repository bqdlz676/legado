package io.legado.app.core.host.sleevefit

/**
 * 长度贴合统计只读快照。
 * 为什么独立：埋点只关心落在哪一态，不关心文案；
 * 适用条件：每次 [SleevefitHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 覆盖达标；degradedCount 露脊；
 * emptyCount 书高为零；failedCount 尺寸为负或非法。
 */
data class SleevefitStats(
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

        fun stateOf(result: SleevefitResult): String = when (result) {
            is SleevefitResult.Ready -> STATE_READY
            is SleevefitResult.Degraded -> STATE_DEGRADED
            is SleevefitResult.Empty -> STATE_EMPTY
            is SleevefitResult.Failed -> STATE_FAILED
        }

        fun of(result: SleevefitResult): SleevefitStats = when (result) {
            is SleevefitResult.Ready -> SleevefitStats(readyCount = 1)
            is SleevefitResult.Degraded -> SleevefitStats(degradedCount = 1)
            is SleevefitResult.Empty -> SleevefitStats(emptyCount = 1)
            is SleevefitResult.Failed -> SleevefitStats(failedCount = 1)
        }

        fun merge(a: SleevefitStats, b: SleevefitStats): SleevefitStats = SleevefitStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
