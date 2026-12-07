package io.legado.app.core.host.bindstitch

/**
 * 针孔排布统计只读快照。
 * 为什么独立：埋点只关心孔数与补针次数，不参与栅格判定；
 * 适用条件：每次 [BindstitchHost.resolve] 出结果时调一次 [of]。
 *
 * 口径：readyCount 正常栅格；degradedCount 脊高不足落单孔；emptyCount 脊高为零；
 * failedCount 入参非法；holeTotal 累计孔数；extraCount 累计建议补针次数。
 */
data class BindstitchStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val holeTotal: Int = 0,
    val extraCount: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: BindstitchResult): String = when (result) {
            is BindstitchResult.Ready -> STATE_READY
            is BindstitchResult.Degraded -> STATE_DEGRADED
            is BindstitchResult.Empty -> STATE_EMPTY
            is BindstitchResult.Failed -> STATE_FAILED
        }

        fun of(result: BindstitchResult): BindstitchStats = when (result) {
            is BindstitchResult.Ready -> BindstitchStats(
                readyCount = 1,
                holeTotal = result.holeCount,
                extraCount = if (result.needExtraStitch) 1 else 0
            )

            is BindstitchResult.Degraded -> BindstitchStats(
                degradedCount = 1,
                holeTotal = result.holeCount
            )

            is BindstitchResult.Empty -> BindstitchStats(emptyCount = 1)
            is BindstitchResult.Failed -> BindstitchStats(failedCount = 1)
        }

        fun merge(a: BindstitchStats, b: BindstitchStats): BindstitchStats = BindstitchStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            holeTotal = a.holeTotal + b.holeTotal,
            extraCount = a.extraCount + b.extraCount
        )
    }
}
