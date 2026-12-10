package io.legado.app.core.host.fiberwashweight

/**
 * 双权重排序统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 非法入参次数；emptyCount = 空榜次数；
 * rankedCount = 正常出榜次数；balancedCount = 均衡方案次数；firstCount = 定量优先方案次数；
 * tieCount = 出现同分并列次数；topKCount / blankIdCount / negativeCount 为非法原因分因计数。
 */
data class FiberwashweightStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val rankedCount: Int = 0,
    val balancedCount: Int = 0,
    val firstCount: Int = 0,
    val tieCount: Int = 0,
    val topKCount: Int = 0,
    val blankIdCount: Int = 0,
    val negativeCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "rankedCount" to rankedCount,
        "balancedCount" to balancedCount,
        "firstCount" to firstCount,
        "tieCount" to tieCount,
        "topKCount" to topKCount,
        "blankIdCount" to blankIdCount,
        "negativeCount" to negativeCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FiberwashweightStats = FiberwashweightStats()
    }
}
