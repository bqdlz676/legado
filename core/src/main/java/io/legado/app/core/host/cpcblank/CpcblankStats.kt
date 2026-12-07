package io.legado.app.core.host.cpcblank

/**
 * 空态归因统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 年份倒置 / 序号越界 /
 * 计数为负被记非法的次数；emptyCount = 命中三种空态的次数；sparseCount = 过疏降级次数；
 * readyCount = 就绪次数；rejectedCount 本包无拒收支路，恒为 0。
 */
data class CpcblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val sparseCount: Int = 0,
    val readyCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "sparseCount" to sparseCount,
        "readyCount" to readyCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CpcblankStats = CpcblankStats()
    }
}
