package io.legado.app.core.host.slipcaseblank

/**
 * 空态统计只读快照。
 * 为什么独立：观测只累加四态命中次数，不参与空态判定；
 * 适用条件：每次 [SlipcaseblankHost.resolve] 出结果时调一次 [of]。
 *
 * 口径：readyCount 正常展示；degradedCount 超抽；emptyCount 空态命中；
 * failedCount 入参非法；emptyReasonCount 细分三种空态各计一次。
 */
data class SlipcaseblankStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val emptyShelfCount: Int = 0,
    val badCavityCount: Int = 0,
    val noDrawCount: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        const val REASON_EMPTY_SHELF = "slipcase.blank.empty_shelf"
        const val REASON_BAD_CAVITY = "slipcase.blank.bad_cavity"
        const val REASON_NO_DRAW = "slipcase.blank.no_draw"

        fun stateOf(result: SlipcaseblankResult): String = when (result) {
            is SlipcaseblankResult.Ready -> STATE_READY
            is SlipcaseblankResult.Degraded -> STATE_DEGRADED
            is SlipcaseblankResult.Empty -> STATE_EMPTY
            is SlipcaseblankResult.Failed -> STATE_FAILED
        }

        fun of(result: SlipcaseblankResult): SlipcaseblankStats = when (result) {
            is SlipcaseblankResult.Ready -> SlipcaseblankStats(readyCount = 1)
            is SlipcaseblankResult.Degraded -> SlipcaseblankStats(degradedCount = 1)
            is SlipcaseblankResult.Empty -> when (result.reasonKey) {
                REASON_EMPTY_SHELF -> SlipcaseblankStats(
                    emptyCount = 1,
                    emptyShelfCount = 1
                )

                REASON_BAD_CAVITY -> SlipcaseblankStats(
                    emptyCount = 1,
                    badCavityCount = 1
                )

                REASON_NO_DRAW -> SlipcaseblankStats(
                    emptyCount = 1,
                    noDrawCount = 1
                )

                else -> SlipcaseblankStats(emptyCount = 1)
            }

            is SlipcaseblankResult.Failed -> SlipcaseblankStats(failedCount = 1)
        }

        fun merge(a: SlipcaseblankStats, b: SlipcaseblankStats): SlipcaseblankStats =
            SlipcaseblankStats(
                readyCount = a.readyCount + b.readyCount,
                degradedCount = a.degradedCount + b.degradedCount,
                emptyCount = a.emptyCount + b.emptyCount,
                failedCount = a.failedCount + b.failedCount,
                emptyShelfCount = a.emptyShelfCount + b.emptyShelfCount,
                badCavityCount = a.badCavityCount + b.badCavityCount,
                noDrawCount = a.noDrawCount + b.noDrawCount
            )
    }
}
