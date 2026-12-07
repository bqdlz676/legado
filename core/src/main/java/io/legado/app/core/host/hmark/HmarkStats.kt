package io.legado.app.core.host.hmark

/**
 * 五种高亮参数统计只读快照。
 * 为什么独立：埋点只关心落在哪一态与点线类次数，不关心几何参数本身；
 * 适用条件：每次 [HmarkHost.evaluate] 出结果时调一次 [of]，统计不参与状态判定。
 *
 * 口径：readyCount 参数齐备；degradedCount 笔画过粗；emptyCount 字高 / 笔画宽缺参；
 * failedCount 类型非法 / 尺寸负值 / 时刻非法；dottedCount 点线类命中次数。
 */
data class HmarkStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val dottedCount: Int = 0,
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
        "dottedCount" to dottedCount,
        "total" to total,
    )

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: HmarkStats = HmarkStats()

        /** 结果态名：供埋点分组，不参与判定。 */
        fun stateOf(result: MarkResult): String = when (result) {
            is MarkResult.Ready -> STATE_READY
            is MarkResult.Degraded -> STATE_DEGRADED
            is MarkResult.Empty -> STATE_EMPTY
            is MarkResult.Failed -> STATE_FAILED
        }

        /** 单条结果计数：各态只加自己的桶；点线类（类型 4）另计一桶。 */
        fun of(result: MarkResult): HmarkStats = when (result) {
            is MarkResult.Ready -> HmarkStats(
                readyCount = 1,
                dottedCount = if (result.markType == HmarkHost.TYPE_DOTTED) 1 else 0,
            )
            is MarkResult.Degraded -> HmarkStats(
                degradedCount = 1,
                dottedCount = if (result.markType == HmarkHost.TYPE_DOTTED) 1 else 0,
            )
            is MarkResult.Empty -> HmarkStats(emptyCount = 1)
            is MarkResult.Failed -> HmarkStats(failedCount = 1)
        }

        /** 两次统计合并：逐桶相加，供跨批次汇总。 */
        fun merge(a: HmarkStats, b: HmarkStats): HmarkStats = HmarkStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            dottedCount = a.dottedCount + b.dottedCount,
        )
    }
}
