package io.legado.app.core.host.dryrack

/**
 * 双权重排序统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rankedEventCount = 成功产出排序的次数；
 * rankedBatchCount = 参与排序的合法批次总数；invalidBatchCount = 被剔除的非法批次总数；
 * emptyCount = 空批次数；schemeSwitchCount = 切换权重方案次数。
 */
data class DryRackStats(
    val eventTotal: Int = 0,
    val rankedEventCount: Int = 0,
    val rankedBatchCount: Int = 0,
    val invalidBatchCount: Int = 0,
    val emptyCount: Int = 0,
    val schemeSwitchCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rankedEventCount" to rankedEventCount,
        "rankedBatchCount" to rankedBatchCount,
        "invalidBatchCount" to invalidBatchCount,
        "emptyCount" to emptyCount,
        "schemeSwitchCount" to schemeSwitchCount,
    )

    /** 平均每次排序参与批次数；无排序事件为 0，分母先判零。 */
    fun avgBatchesPerEvent(): Double =
        if (rankedEventCount == 0) 0.0 else rankedBatchCount.toDouble() / rankedEventCount

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DryRackStats = DryRackStats()
    }
}
