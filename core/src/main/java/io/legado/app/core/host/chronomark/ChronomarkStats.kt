package io.legado.app.core.host.chronomark

/**
 * 纪元标注统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = 起止倒置被拒收的段数；
 * invalidCount = DataMissing 次数；dedupedCount = 完全同段名被合并、只留首条的段数；
 * dualCount = 跨界双纪年条目数；fallbackCount = 段外回退公元直记的条目数。
 */
data class ChronomarkStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val dedupedCount: Int = 0,
    val dualCount: Int = 0,
    val fallbackCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "dedupedCount" to dedupedCount,
        "dualCount" to dualCount,
        "fallbackCount" to fallbackCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ChronomarkStats = ChronomarkStats()
    }
}
