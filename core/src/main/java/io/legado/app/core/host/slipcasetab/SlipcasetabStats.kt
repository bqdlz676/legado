package io.legado.app.core.host.slipcasetab

/**
 * 扣手位统计只读快照。
 * 为什么独立：观测只累加居中与指宽达标次数，不参与定位判定；
 * 适用条件：每次 [SlipcasetabHost.resolve] 出结果时调一次 [of]。
 *
 * 口径：readyCount 定位正常；degradedCount 扣手越界；emptyCount 套高为零；
 * failedCount 入参非法；centeredCount 累计居中次数；widenCount 累计需加宽次数。
 */
data class SlipcasetabStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val centeredCount: Int = 0,
    val widenCount: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: SlipcasetabResult): String = when (result) {
            is SlipcasetabResult.Ready -> STATE_READY
            is SlipcasetabResult.Degraded -> STATE_DEGRADED
            is SlipcasetabResult.Empty -> STATE_EMPTY
            is SlipcasetabResult.Failed -> STATE_FAILED
        }

        fun of(result: SlipcasetabResult): SlipcasetabStats = when (result) {
            is SlipcasetabResult.Ready -> SlipcasetabStats(
                readyCount = 1,
                centeredCount = if (result.centered) 1 else 0,
                widenCount = if (result.needWiden) 1 else 0
            )

            is SlipcasetabResult.Degraded -> SlipcasetabStats(degradedCount = 1)
            is SlipcasetabResult.Empty -> SlipcasetabStats(emptyCount = 1)
            is SlipcasetabResult.Failed -> SlipcasetabStats(failedCount = 1)
        }

        fun merge(a: SlipcasetabStats, b: SlipcasetabStats): SlipcasetabStats = SlipcasetabStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            centeredCount = a.centeredCount + b.centeredCount,
            widenCount = a.widenCount + b.widenCount
        )
    }
}
