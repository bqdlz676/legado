package io.legado.app.core.host.bmksort

/**
 * 书签排序统计只读快照（为什么单独成类：壳层观测打点只读统计，不参与状态判定；
 * 适用条件：每单结果出来调 [of] 一次，状态名字串只从 [stateOf] 取，不许各处自拼）。
 *
 * 口径：readyCount 正常出结果次数；degradedCount 超上限截断次数；emptyCount 无书签次数；
 * failedCount 入参非法次数；duplicateCount 累计去重条数；movedTotal 累计被移动条目数。
 */
data class BmksortStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val duplicateCount: Int = 0,
    val movedTotal: Int = 0,
    val culledTotal: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: BmksortResult): String = when (result) {
            is BmksortResult.Ready -> STATE_READY
            is BmksortResult.Degraded -> STATE_DEGRADED
            is BmksortResult.Empty -> STATE_EMPTY
            is BmksortResult.Failed -> STATE_FAILED
        }

        /** 把一次结果折算成统计增量；四态各计一次，累计量只在 Ready/Degraded 里取。 */
        fun of(result: BmksortResult): BmksortStats = when (result) {
            is BmksortResult.Ready -> BmksortStats(
                readyCount = 1,
                duplicateCount = result.duplicates.size,
                movedTotal = result.moved
            )

            is BmksortResult.Degraded -> BmksortStats(
                degradedCount = 1,
                culledTotal = result.culled
            )

            is BmksortResult.Empty -> BmksortStats(emptyCount = 1)

            is BmksortResult.Failed -> BmksortStats(failedCount = 1)
        }

        /** 多单结果合并：只做字段相加，不做任何判定。 */
        fun merge(a: BmksortStats, b: BmksortStats): BmksortStats = BmksortStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            duplicateCount = a.duplicateCount + b.duplicateCount,
            movedTotal = a.movedTotal + b.movedTotal,
            culledTotal = a.culledTotal + b.culledTotal
        )
    }
}
