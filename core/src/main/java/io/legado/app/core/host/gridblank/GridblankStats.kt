package io.legado.app.core.host.gridblank

/**
 * 方格空态统计只读快照。
 * 为什么独立：埋点只关心落在哪一空态，不关心文案；
 * 适用条件：每次 [GridblankHost.diagnose] 出结果时调一次 [of]。
 *
 * 口径：readyCount 正常装配；degradedCount 格大于版心；
 * emptyCount 边长为零 / 版心非法 / 压深为零；failedCount 输入负值拒入。
 */
data class GridblankStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0
) {
    /** 诊断总次数 = 四态计数之和。 */
    val total: Int
        get() = readyCount + degradedCount + emptyCount + failedCount

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "total" to total
    )

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        /** 结果态名：供埋点分组，不参与判定。 */
        fun stateOf(result: GridblankResult): String = when (result) {
            is GridblankResult.Ready -> STATE_READY
            is GridblankResult.Degraded -> STATE_DEGRADED
            is GridblankResult.Empty -> STATE_EMPTY
            is GridblankResult.Failed -> STATE_FAILED
        }

        /** 单条结果计数：各态只加自己的桶。 */
        fun of(result: GridblankResult): GridblankStats = when (result) {
            is GridblankResult.Ready -> GridblankStats(readyCount = 1)
            is GridblankResult.Degraded -> GridblankStats(degradedCount = 1)
            is GridblankResult.Empty -> GridblankStats(emptyCount = 1)
            is GridblankResult.Failed -> GridblankStats(failedCount = 1)
        }

        /** 两次统计合并：逐桶相加，供跨批次汇总。 */
        fun merge(a: GridblankStats, b: GridblankStats): GridblankStats = GridblankStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount
        )
    }
}
