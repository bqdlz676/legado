package io.legado.app.core.host.selectionmenu

/**
 * 选词菜单统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 空文本选中或点了不可用动作；
 * 去重数 = 同文本同区间重复 Select 未重建菜单；交换数 = 端点 start>end 被自动交换；
 * 翻转数 = 上方空间不足、菜单朝下弹出。空序列记 [Empty]，不除零。
 */
data class SelectionMenuStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val dedupCount: Int = 0,
    val swappedCount: Int = 0,
    val flippedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "dedupCount" to dedupCount,
        "swappedCount" to swappedCount,
        "flippedCount" to flippedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SelectionMenuStats = SelectionMenuStats()
    }
}
