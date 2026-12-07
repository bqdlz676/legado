package io.legado.app.core.host.silkskeinweight

/**
 * 双权重排序统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 成功出榜次数；
 * emptyCount = 有效条目为空次数；invalidCount = 批次非法/非数次数；
 * invalidItemCount = 被剔除的单条绣品数；balancedCount / fineFirstCount = 两方案各用次数；
 * rankedItemTotal = 累计进入榜单的条目数。
 */
data class SilkskeinweightStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val emptyCount: Int = 0,
    val invalidCount: Int = 0,
    val invalidItemCount: Int = 0,
    val balancedCount: Int = 0,
    val fineFirstCount: Int = 0,
    val rankedItemTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "emptyCount" to emptyCount,
        "invalidCount" to invalidCount,
        "invalidItemCount" to invalidItemCount,
        "balancedCount" to balancedCount,
        "fineFirstCount" to fineFirstCount,
        "rankedItemTotal" to rankedItemTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SilkskeinweightStats = SilkskeinweightStats()
    }
}
