package io.legado.app.core.host.chapslide

/**
 * 章节平移过渡统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 画布宽度非法次数；
 * clampedCount = 进度越界被夹紧次数；forwardCount = 向前取样次数；
 * backwardCount = 回退取样次数；edgeCount = 命中 0 或 1000 端点次数。
 */
data class ChapslideStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val forwardCount: Int = 0,
    val backwardCount: Int = 0,
    val edgeCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "forwardCount" to forwardCount,
        "backwardCount" to backwardCount,
        "edgeCount" to edgeCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ChapslideStats = ChapslideStats()
    }
}
