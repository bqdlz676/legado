package io.legado.app.core.host.marginclash

/**
 * 冲突排布只读统计快照。
 * 为什么独立：版式分析只看冲突条数、外移条数与累计重叠对，不读逐条坐标；
 * 适用条件：每次 [MarginclashHost.arrange] 调一次 [of]，跨页用 [merge] 累加。
 *
 * 口径：readyCount 成功排布；degradedCount 超限截断；emptyCount 无批注；
 * failedCount 入参非法；pairTotal 累计重叠对数；shiftTotal 累计外移条数。
 */
data class MarginclashStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val pairTotal: Int = 0,
    val shiftTotal: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: MarginclashResult): String = when (result) {
            is MarginclashResult.Ready -> STATE_READY
            is MarginclashResult.Degraded -> STATE_DEGRADED
            is MarginclashResult.Empty -> STATE_EMPTY
            is MarginclashResult.Failed -> STATE_FAILED
        }

        fun of(result: MarginclashResult): MarginclashStats = when (result) {
            is MarginclashResult.Ready -> MarginclashStats(
                readyCount = 1,
                pairTotal = result.overlapPairs,
                shiftTotal = result.movedCount
            )

            is MarginclashResult.Degraded -> MarginclashStats(degradedCount = 1)
            is MarginclashResult.Empty -> MarginclashStats(emptyCount = 1)
            is MarginclashResult.Failed -> MarginclashStats(failedCount = 1)
        }

        fun merge(a: MarginclashStats, b: MarginclashStats): MarginclashStats = MarginclashStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            pairTotal = a.pairTotal + b.pairTotal,
            shiftTotal = a.shiftTotal + b.shiftTotal
        )
    }
}
