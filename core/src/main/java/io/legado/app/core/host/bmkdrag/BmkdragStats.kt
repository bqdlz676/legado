package io.legado.app.core.host.bmkdrag

/**
 * 书签拖拽统计只读快照（为什么独立：观测打点只需增量，不参与落位判定；
 * 适用条件：每次 [drop] 结果送给壳层时调一次 [of]，状态名只从 [stateOf] 取）。
 *
 * 口径：readyCount 正常落位；degradedCount 越界夹紧；emptyCount 项数不足；
 * failedCount 起点非法；clampedTotal 累计夹紧格数；noopCount 落回原位次数。
 */
data class BmkdragStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val clampedTotal: Int = 0,
    val noopCount: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: BmkdragResult): String = when (result) {
            is BmkdragResult.Ready -> STATE_READY
            is BmkdragResult.Degraded -> STATE_DEGRADED
            is BmkdragResult.Empty -> STATE_EMPTY
            is BmkdragResult.Failed -> STATE_FAILED
        }

        fun of(result: BmkdragResult): BmkdragStats = when (result) {
            is BmkdragResult.Ready -> BmkdragStats(
                readyCount = 1,
                noopCount = if (result.noop) 1 else 0
            )

            is BmkdragResult.Degraded -> BmkdragStats(
                degradedCount = 1,
                clampedTotal = result.clampedBy
            )

            is BmkdragResult.Empty -> BmkdragStats(emptyCount = 1)

            is BmkdragResult.Failed -> BmkdragStats(failedCount = 1)
        }

        fun merge(a: BmkdragStats, b: BmkdragStats): BmkdragStats = BmkdragStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            clampedTotal = a.clampedTotal + b.clampedTotal,
            noopCount = a.noopCount + b.noopCount
        )
    }
}
