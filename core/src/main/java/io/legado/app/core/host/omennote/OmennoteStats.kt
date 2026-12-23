package io.legado.app.core.host.omennote

/**
 * 异象条目统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = 本包无拒收支路，恒 0；
 * invalidCount = NoteMissing 被记非法的次数；dedupedCount = 本包无跨卷去重支路，恒 0；
 * unknownCount = 本包无缺失字段支路，恒 0；mergedCount = 被合并的重复记录数；
 * entryCount = 归档条目总数。
 */
data class OmennoteStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val dedupedCount: Int = 0,
    val unknownCount: Int = 0,
    val mergedCount: Int = 0,
    val entryCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "dedupedCount" to dedupedCount,
        "unknownCount" to unknownCount,
        "mergedCount" to mergedCount,
        "entryCount" to entryCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: OmennoteStats = OmennoteStats()
    }
}
