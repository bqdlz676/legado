package io.legado.app.core.host.shelfact

/**
 * 书架操作可用性统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的事件总数；disabledCount = 被禁用闸口累计；
 * emptySelectionCount = 空选次数；allCachedCount / noneCachedCount / allReadCount
 * 为对应数据条件禁用次数；invalidCount = 选中数量非法次数。空序列记 Empty，不除零。
 */
data class ShelfactStats(
    val eventTotal: Int = 0,
    val disabledCount: Int = 0,
    val emptySelectionCount: Int = 0,
    val allCachedCount: Int = 0,
    val noneCachedCount: Int = 0,
    val allReadCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "disabledCount" to disabledCount,
        "emptySelectionCount" to emptySelectionCount,
        "allCachedCount" to allCachedCount,
        "noneCachedCount" to noneCachedCount,
        "allReadCount" to allReadCount,
        "invalidCount" to invalidCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShelfactStats = ShelfactStats()
    }
}
