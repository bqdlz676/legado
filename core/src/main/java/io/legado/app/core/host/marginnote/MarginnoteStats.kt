package io.legado.app.core.host.marginnote

/**
 * 摆放结果只读统计快照。
 * 为什么独立：埋点只关心命中了哪类摆放与翻转次数，不关心坐标明细；
 * 适用条件：每次 [MarginnoteHost.place] 调一次 [of]，跨页用 [merge] 累加。
 *
 * 口径：readyCount 成功摆放；degradedCount 两侧不足降级；emptyCount 零高度注文；
 * failedCount 入参非法；flippedCount 其中向上翻转的条数。
 */
data class MarginnoteStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val flippedCount: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: MarginnoteResult): String = when (result) {
            is MarginnoteResult.Ready -> STATE_READY
            is MarginnoteResult.Degraded -> STATE_DEGRADED
            is MarginnoteResult.Empty -> STATE_EMPTY
            is MarginnoteResult.Failed -> STATE_FAILED
        }

        fun of(result: MarginnoteResult): MarginnoteStats = when (result) {
            is MarginnoteResult.Ready -> MarginnoteStats(
                readyCount = 1,
                flippedCount = if (result.flipped) 1 else 0
            )

            is MarginnoteResult.Degraded -> MarginnoteStats(degradedCount = 1)
            is MarginnoteResult.Empty -> MarginnoteStats(emptyCount = 1)
            is MarginnoteResult.Failed -> MarginnoteStats(failedCount = 1)
        }

        fun merge(a: MarginnoteStats, b: MarginnoteStats): MarginnoteStats = MarginnoteStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            flippedCount = a.flippedCount + b.flippedCount
        )
    }
}
