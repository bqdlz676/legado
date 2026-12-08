package io.legado.app.core.host.htheme

/**
 * 四主题参数统计只读快照。
 * 为什么独立：埋点只关心落在哪一态与高对比启用次数，不关心色阶本身；
 * 适用条件：每次 [HthemeHost.evaluate] 出结果时调一次 [of]，统计不参与状态判定。
 *
 * 口径：readyCount 参数齐备；degradedCount 纸面过窄；emptyCount 纸宽 / 纸高缺参；
 * failedCount 序号越界 / 尺寸负值 / 时刻非法；contrastCount 暗底高对比启用次数。
 */
data class HthemeStats(
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val contrastCount: Int = 0,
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
        "contrastCount" to contrastCount,
        "total" to total,
    )

    companion object {
        const val STATE_READY = "Ready"
        const val STATE_DEGRADED = "Degraded"
        const val STATE_EMPTY = "Empty"
        const val STATE_FAILED = "Failed"

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: HthemeStats = HthemeStats()

        /** 结果态名：供埋点分组，不参与判定。 */
        fun stateOf(result: ThemeResult): String = when (result) {
            is ThemeResult.Ready -> STATE_READY
            is ThemeResult.Degraded -> STATE_DEGRADED
            is ThemeResult.Empty -> STATE_EMPTY
            is ThemeResult.Failed -> STATE_FAILED
        }

        /** 单条结果计数：各态只加自己的桶；高对比另计一桶。 */
        fun of(result: ThemeResult): HthemeStats = when (result) {
            is ThemeResult.Ready -> HthemeStats(
                readyCount = 1,
                contrastCount = if (result.highContrast) 1 else 0,
            )
            is ThemeResult.Degraded -> HthemeStats(
                degradedCount = 1,
                contrastCount = if (result.highContrast) 1 else 0,
            )
            is ThemeResult.Empty -> HthemeStats(emptyCount = 1)
            is ThemeResult.Failed -> HthemeStats(failedCount = 1)
        }

        /** 两次统计合并：逐桶相加，供跨批次汇总。 */
        fun merge(a: HthemeStats, b: HthemeStats): HthemeStats = HthemeStats(
            readyCount = a.readyCount + b.readyCount,
            degradedCount = a.degradedCount + b.degradedCount,
            emptyCount = a.emptyCount + b.emptyCount,
            failedCount = a.failedCount + b.failedCount,
            contrastCount = a.contrastCount + b.contrastCount,
        )
    }
}
