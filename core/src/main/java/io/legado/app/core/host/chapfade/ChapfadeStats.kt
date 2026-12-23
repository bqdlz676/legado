package io.legado.app.core.host.chapfade

/**
 * 章节淡入淡出统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 时长非法次数；
 * clampedCount = 进度越界被夹紧次数；easedCount = 落在非线性缓动段次数；
 * linearCount = 落在线性段次数；edgeCount = 命中 0 或 1000 端点次数。
 */
data class ChapfadeStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val easedCount: Int = 0,
    val linearCount: Int = 0,
    val edgeCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "easedCount" to easedCount,
        "linearCount" to linearCount,
        "edgeCount" to edgeCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ChapfadeStats = ChapfadeStats()
    }
}
