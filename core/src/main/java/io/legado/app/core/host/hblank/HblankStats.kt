package io.legado.app.core.host.hblank

/**
 * 空态与非法态统计只读快照。
 * 为什么独立：埋点只关心落在哪一态与偏挤次数，不关心文案键本身；
 * 适用条件：每次 [HblankHost.diagnose] 出结果时调一次 [of]，统计不参与状态判定。
 *
 * 口径：readyCount 合法摘要；degradedCount 字数偏挤；emptyCount 三种空态合计；
 * failedCount 负值 / 时刻非法；narrowCount 判需缩字号次数。
 */
data class HblankStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val narrowCount: Int = 0,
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
        "narrowCount" to narrowCount,
        "total" to total,
    )

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: HblankStats = HblankStats()

        /** 结果态名：供埋点分组，不参与判定。 */
        fun stateOf(result: BlankResult): String = when (result) {
            is BlankResult.Ready -> STATE_READY
            is BlankResult.Degraded -> STATE_DEGRADED
            is BlankResult.Empty -> STATE_EMPTY
            is BlankResult.Failed -> STATE_FAILED
        }

        /** 单条结果计数：各态只加自己的桶；偏挤另计一桶。 */
        fun of(result: BlankResult): HblankStats = when (result) {
            is BlankResult.Ready -> HblankStats(readyCount = 1)
            is BlankResult.Degraded -> HblankStats(degradedCount = 1, narrowCount = 1)
            is BlankResult.Empty -> HblankStats(emptyCount = 1)
            is BlankResult.Failed -> HblankStats(failedCount = 1)
        }

        /** 两次统计合并：逐桶相加，供跨批次汇总。 */
        fun merge(a: HblankStats, b: HblankStats): HblankStats = HblankStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            narrowCount = a.narrowCount + b.narrowCount,
        )
    }
}
