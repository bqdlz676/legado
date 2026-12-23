package io.legado.app.core.host.chronoscan

/**
 * 事件扫描统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = 空 id / 空标签被拒收的条数；
 * invalidCount = DataMissing 与空输入被记非法的次数；dedupedCount = 完全同 id 被合并、
 * 只保留首条的条数；unknownCount = 年份缺失落末尾的条数；clampedCount 本包无对应支路，
 * 恒为 0。
 */
data class ChronoscanStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val dedupedCount: Int = 0,
    val unknownCount: Int = 0,
    val clampedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "dedupedCount" to dedupedCount,
        "unknownCount" to unknownCount,
        "clampedCount" to clampedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ChronoscanStats = ChronoscanStats()
    }
}
