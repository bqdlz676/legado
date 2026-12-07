package io.legado.app.core.host.hingeblank

/**
 * 压槽空态统计只读快照。
 * 为什么独立：埋点只关心落在哪一空态，不关心文案；
 * 适用条件：每次 [HingeblankHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 装配正常；degradedCount 槽浅建议加深；
 * emptyCount 槽深为零或轴长为零；failedCount 负值或封厚非法。
 */
data class HingeblankStats(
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

        fun stateOf(result: HingeblankResult): String = when (result) {
            is HingeblankResult.Ready -> STATE_READY
            is HingeblankResult.Degraded -> STATE_DEGRADED
            is HingeblankResult.Empty -> STATE_EMPTY
            is HingeblankResult.Failed -> STATE_FAILED
        }

        fun of(result: HingeblankResult): HingeblankStats = when (result) {
            is HingeblankResult.Ready -> HingeblankStats(readyCount = 1)
            is HingeblankResult.Degraded -> HingeblankStats(degradedCount = 1)
            is HingeblankResult.Empty -> HingeblankStats(emptyCount = 1)
            is HingeblankResult.Failed -> HingeblankStats(failedCount = 1)
        }

        fun merge(a: HingeblankStats, b: HingeblankStats): HingeblankStats = HingeblankStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
