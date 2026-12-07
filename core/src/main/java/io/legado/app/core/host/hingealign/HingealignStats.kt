package io.legado.app.core.host.hingealign

/**
 * 两半对齐统计只读快照。
 * 为什么独立：埋点只关心落在哪一态，不关心文案；
 * 适用条件：每次 [HingealignHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 偏差容差内；degradedCount 需重压；
 * emptyCount 页宽为零；failedCount 负值非法。
 */
data class HingealignStats(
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

        fun stateOf(result: HingealignResult): String = when (result) {
            is HingealignResult.Ready -> STATE_READY
            is HingealignResult.Degraded -> STATE_DEGRADED
            is HingealignResult.Empty -> STATE_EMPTY
            is HingealignResult.Failed -> STATE_FAILED
        }

        fun of(result: HingealignResult): HingealignStats = when (result) {
            is HingealignResult.Ready -> HingealignStats(readyCount = 1)
            is HingealignResult.Degraded -> HingealignStats(degradedCount = 1)
            is HingealignResult.Empty -> HingealignStats(emptyCount = 1)
            is HingealignResult.Failed -> HingealignStats(failedCount = 1)
        }

        fun merge(a: HingealignStats, b: HingealignStats): HingealignStats = HingealignStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
