package io.legado.app.core.host.omenread

/**
 * 异象识别统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = 本包无拒收支路，恒 0；
 * invalidCount = LexiconMissing 被记非法的次数；dedupedCount = 本包无跨段去重支路，恒 0；
 * unknownCount = 本包无缺失字段支路，恒 0；overlapDroppedCount = 重叠被舍弃的命中数；
 * hitCount = 保留下来的命中条目总数。
 */
data class OmenreadStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val dedupedCount: Int = 0,
    val unknownCount: Int = 0,
    val overlapDroppedCount: Int = 0,
    val hitCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "dedupedCount" to dedupedCount,
        "unknownCount" to unknownCount,
        "overlapDroppedCount" to overlapDroppedCount,
        "hitCount" to hitCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: OmenreadStats = OmenreadStats()
    }
}
