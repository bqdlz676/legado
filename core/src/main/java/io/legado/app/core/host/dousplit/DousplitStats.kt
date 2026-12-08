package io.legado.app.core.host.dousplit

/**
 * 再切分统计只读快照（为什么独立：观测与计算分离，便于壳层只看增量；
 * 适用条件：每次 [DousplitHost.split] 调一次 [of]）。
 *
 * 口径：readyCount 按标点切成功；degradedCount 硬切；emptyCount 无可切；
 * failedCount 上限非法；segmentTotal 累计片段数；commaTotal 累计命中停顿数。
 */
data class DousplitStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val segmentTotal: Int = 0,
    val commaTotal: Int = 0
) {
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    /** 硬切占比千分比：衡量标点质量，越大说明越依赖硬切。 */
    val hardCutRate: Int
        get() = if (total == 0) 0 else degradedCount * 1000 / total

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        fun stateOf(result: DousplitResult): String = when (result) {
            is DousplitResult.Ready -> STATE_READY
            is DousplitResult.Degraded -> STATE_DEGRADED
            is DousplitResult.Empty -> STATE_EMPTY
            is DousplitResult.Failed -> STATE_FAILED
        }

        fun of(result: DousplitResult): DousplitStats = when (result) {
            is DousplitResult.Ready -> DousplitStats(
                readyCount = 1,
                segmentTotal = result.segments.size,
                commaTotal = result.commaCount
            )

            is DousplitResult.Degraded -> DousplitStats(
                degradedCount = 1,
                segmentTotal = result.segments.size
            )

            is DousplitResult.Empty -> DousplitStats(emptyCount = 1)
            is DousplitResult.Failed -> DousplitStats(failedCount = 1)
        }

        fun merge(a: DousplitStats, b: DousplitStats): DousplitStats = DousplitStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            segmentTotal = a.segmentTotal + b.segmentTotal,
            commaTotal = a.commaTotal + b.commaTotal
        )
    }
}
