package io.legado.app.core.host.shelpane

/**
 * 书架分栏统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的事件总数；clampedCount = 列数越界被钳；
 * emptyCount = 空布局快照次数；invalidCount = 几何参数非法次数。空序列记 Empty，不除零。
 */
data class ShelfpaneStats(
    val eventTotal: Int = 0,
    val clampedCount: Int = 0,
    val emptyCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "clampedCount" to clampedCount,
        "emptyCount" to emptyCount,
        "invalidCount" to invalidCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShelfpaneStats = ShelfpaneStats()
    }
}
