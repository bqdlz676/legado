package io.legado.app.core.host.marginlink

/**
 * 引线布线只读统计快照。
 * 为什么独立：拥挤度分析只看成功布线数、避让次数与超长条数，不描坐标；
 * 适用条件：每次 [MarginlinkHost.route] 调一次 [of]，跨批注用 [merge] 累加。
 *
 * 口径：readyCount 两段或三段折线成功；degradedCount 超长降级；emptyCount 重合；
 * failedCount 入参非法；detourCount 其中避让再折的条数；longCount 超长条数。
 */
data class MarginlinkStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val detourCount: Int = 0,
    val longCount: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: MarginlinkResult): String = when (result) {
            is MarginlinkResult.Ready -> STATE_READY
            is MarginlinkResult.Degraded -> STATE_DEGRADED
            is MarginlinkResult.Empty -> STATE_EMPTY
            is MarginlinkResult.Failed -> STATE_FAILED
        }

        fun of(result: MarginlinkResult): MarginlinkStats = when (result) {
            is MarginlinkResult.Ready -> MarginlinkStats(
                readyCount = 1,
                detourCount = if (result.needsDetour) 1 else 0
            )

            is MarginlinkResult.Degraded -> MarginlinkStats(
                degradedCount = 1,
                longCount = 1
            )

            is MarginlinkResult.Empty -> MarginlinkStats(emptyCount = 1)
            is MarginlinkResult.Failed -> MarginlinkStats(failedCount = 1)
        }

        fun merge(a: MarginlinkStats, b: MarginlinkStats): MarginlinkStats = MarginlinkStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            detourCount = a.detourCount + b.detourCount,
            longCount = a.longCount + b.longCount
        )
    }
}
