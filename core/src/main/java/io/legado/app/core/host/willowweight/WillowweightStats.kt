package io.legado.app.core.host.willowweight

/**
 * 柳族双权重排序统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 枝参数非法次数；
 * emptyCount = 空枝表次数；kInvalidCount = 取头数越界次数；readyCount = 出榜次数；
 * rankedSeenTotal = 累计上榜枝干条数。
 */
data class WillowweightStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val kInvalidCount: Int = 0,
    val readyCount: Int = 0,
    val rankedSeenTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "kInvalidCount" to kInvalidCount,
        "readyCount" to readyCount,
        "rankedSeenTotal" to rankedSeenTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WillowweightStats = WillowweightStats()
    }
}
