package io.legado.app.core.host.slipcasefit

/**
 * 合套统计只读快照。
 * 为什么独立：观测只累加余量与换套次数，不参与换套判定；
 * 适用条件：每次 [SlipcasefitHost.resolve] 出结果时调一次 [of]。
 *
 * 口径：readyCount 合套成功；degradedCount 超尺寸塞不进；emptyCount 书籍尺寸为零；
 * failedCount 入参非法；gapTotal 累计两轴余量之和；swapCount 累计需换套次数。
 */
data class SlipcasefitStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val gapTotal: Int = 0,
    val swapCount: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: SlipcasefitResult): String = when (result) {
            is SlipcasefitResult.Ready -> STATE_READY
            is SlipcasefitResult.Degraded -> STATE_DEGRADED
            is SlipcasefitResult.Empty -> STATE_EMPTY
            is SlipcasefitResult.Failed -> STATE_FAILED
        }

        fun of(result: SlipcasefitResult): SlipcasefitStats = when (result) {
            is SlipcasefitResult.Ready -> SlipcasefitStats(
                readyCount = 1,
                gapTotal = result.lengthGap + result.heightGap,
                swapCount = if (result.needSwap) 1 else 0
            )

            is SlipcasefitResult.Degraded -> SlipcasefitStats(
                degradedCount = 1,
                gapTotal = result.lengthGap + result.heightGap
            )

            is SlipcasefitResult.Empty -> SlipcasefitStats(emptyCount = 1)
            is SlipcasefitResult.Failed -> SlipcasefitStats(failedCount = 1)
        }

        fun merge(a: SlipcasefitStats, b: SlipcasefitStats): SlipcasefitStats = SlipcasefitStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            gapTotal = a.gapTotal + b.gapTotal,
            swapCount = a.swapCount + b.swapCount
        )
    }
}
