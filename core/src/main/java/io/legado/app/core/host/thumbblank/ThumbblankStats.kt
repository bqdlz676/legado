package io.legado.app.core.host.thumbblank

/**
 * 空态判定统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；emptyCount = 无章节或轨道未就绪次数；
 * failedCount = 负参数异常次数；outOfRangeCount = 页码越界次数；readyCount = 常规就绪次数。
 */
data class ThumbblankStats(
    val eventTotal: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val outOfRangeCount: Int = 0,
    val readyCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "outOfRangeCount" to outOfRangeCount,
        "readyCount" to readyCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ThumbblankStats = ThumbblankStats()
    }
}
