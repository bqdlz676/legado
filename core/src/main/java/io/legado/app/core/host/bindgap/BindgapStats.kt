package io.legado.app.core.host.bindgap

/**
 * 帖间缝隙统计只读快照。
 * 为什么独立：观测只累加缝隙与衬条，不参与加衬判定；
 * 适用条件：每次 [BindgapHost.resolve] 出结果时调一次 [of]。
 *
 * 口径：readyCount 正常缝隙；degradedCount 张力拉满；emptyCount 帖厚为零；
 * failedCount 入参非法；gapTotal 累计缝隙；linerTotal 累计衬条数。
 */
data class BindgapStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val gapTotal: Int = 0,
    val linerTotal: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: BindgapResult): String = when (result) {
            is BindgapResult.Ready -> STATE_READY
            is BindgapResult.Degraded -> STATE_DEGRADED
            is BindgapResult.Empty -> STATE_EMPTY
            is BindgapResult.Failed -> STATE_FAILED
        }

        fun of(result: BindgapResult): BindgapStats = when (result) {
            is BindgapResult.Ready -> BindgapStats(
                readyCount = 1,
                gapTotal = result.gap,
                linerTotal = result.insertCount
            )

            is BindgapResult.Degraded -> BindgapStats(
                degradedCount = 1,
                gapTotal = result.gap
            )

            is BindgapResult.Empty -> BindgapStats(emptyCount = 1)
            is BindgapResult.Failed -> BindgapStats(failedCount = 1)
        }

        fun merge(a: BindgapStats, b: BindgapStats): BindgapStats = BindgapStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            gapTotal = a.gapTotal + b.gapTotal,
            linerTotal = a.linerTotal + b.linerTotal
        )
    }
}
