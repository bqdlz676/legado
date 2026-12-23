package io.legado.app.core.host.hpreset

/**
 * 横排预设统计只读快照。
 * 为什么独立：埋点只关心落在哪一态与缩字号次数，不关心容量参数本身；
 * 适用条件：每次 [HpresetHost.evaluate] 出结果时调一次 [of]，统计不参与状态判定。
 *
 * 口径：readyCount 容量齐备；degradedCount 字数不足或版面过紧；
 * emptyCount 缺字号或缺页宽；failedCount 负值 / 时刻非法；shrinkCount 判需缩字号次数。
 */
data class HpresetStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val shrinkCount: Int = 0,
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
        "shrinkCount" to shrinkCount,
        "total" to total,
    )

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: HpresetStats = HpresetStats()

        /** 结果态名：供埋点分组，不参与判定。 */
        fun stateOf(result: PresetResult): String = when (result) {
            is PresetResult.Ready -> STATE_READY
            is PresetResult.Degraded -> STATE_DEGRADED
            is PresetResult.Empty -> STATE_EMPTY
            is PresetResult.Failed -> STATE_FAILED
        }

        /** 单条结果计数：各态只加自己的桶；需缩字号另计一桶。 */
        fun of(result: PresetResult): HpresetStats = when (result) {
            is PresetResult.Ready -> HpresetStats(readyCount = 1)
            is PresetResult.Degraded -> HpresetStats(
                degradedCount = 1,
                shrinkCount = if (result.needsShrink) 1 else 0,
            )
            is PresetResult.Empty -> HpresetStats(emptyCount = 1)
            is PresetResult.Failed -> HpresetStats(failedCount = 1)
        }

        /** 两次统计合并：逐桶相加，供跨批次汇总。 */
        fun merge(a: HpresetStats, b: HpresetStats): HpresetStats = HpresetStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            shrinkCount = a.shrinkCount + b.shrinkCount,
        )
    }
}
