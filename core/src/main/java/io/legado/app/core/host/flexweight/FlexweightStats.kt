package io.legado.app.core.host.flexweight

/**
 * 双权重排序累计统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 正常出榜次数；emptyCount = 空清单次数；
 * degradedCount = 取Top数越界已钳制次数；failedCount = 非法入参次数；balancedCount = 均衡方案次数；
 * thriftCount = 省毫优先方案次数；rankedItemCount = 累计入榜条目数；clampedCount = 钳制次数。
 */
data class FlexweightStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val failedCount: Int = 0,
    val balancedCount: Int = 0,
    val thriftCount: Int = 0,
    val rankedItemCount: Int = 0,
    val clampedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "failedCount" to failedCount,
        "balancedCount" to balancedCount,
        "thriftCount" to thriftCount,
        "rankedItemCount" to rankedItemCount,
        "clampedCount" to clampedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FlexweightStats = FlexweightStats()
    }
}
