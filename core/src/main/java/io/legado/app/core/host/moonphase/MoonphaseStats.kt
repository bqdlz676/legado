package io.legado.app.core.host.moonphase

/**
 * 月相统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = dayIndex < 0；
 * 新月数 = ageDays 0 / 29；满月数 = ageDays 14 / 15；
 * 幂等数 = 同一索引重复下发；成功数 = 被接受并改了状态的事件。
 */
data class MoonphaseStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val newMoonCount: Int = 0,
    val fullMoonCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "newMoonCount" to newMoonCount,
        "fullMoonCount" to fullMoonCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: MoonphaseStats = MoonphaseStats()
    }
}
