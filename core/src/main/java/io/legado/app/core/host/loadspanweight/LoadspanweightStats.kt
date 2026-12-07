package io.legado.app.core.host.loadspanweight

/**
 * 双权重排序统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；addCount = 成功入账候选数；
 * rejectedAddCount = 非法入参被拒次数（空白 id、负值）；duplicateCount = 重复 id 被拒次数；
 * rankCount = 出榜次数；emptyRankCount = 空候选出榜次数；resetCount = 复位次数。
 */
data class LoadspanweightStats(
    val eventTotal: Int = 0,
    val addCount: Int = 0,
    val rejectedAddCount: Int = 0,
    val duplicateCount: Int = 0,
    val rankCount: Int = 0,
    val emptyRankCount: Int = 0,
    val resetCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "addCount" to addCount,
        "rejectedAddCount" to rejectedAddCount,
        "duplicateCount" to duplicateCount,
        "rankCount" to rankCount,
        "emptyRankCount" to emptyRankCount,
        "resetCount" to resetCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LoadspanweightStats = LoadspanweightStats()
    }
}
