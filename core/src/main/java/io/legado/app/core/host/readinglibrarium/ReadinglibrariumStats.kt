package io.legado.app.core.host.readinglibrarium

/**
 * 书橱间统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 成功数 = 被接受并改了状态的事件；
 * - 拒数 = 预留支路，本包事件集不产生拒收，恒为 0；
 * - 钳制数 = 橱格数或防潮轮次越界被截断的次数（判据①②）；
 * - 霉变数 = 防潮轮次低于阈值、判为霉变的次数（判据④）；
 * - 幂等数 = 与既有橱格数+防潮轮次完全相同的重复设定次数（判据⑤）。
 */
data class LibrariumStats(
    val eventTotal: Int = 0,
    val successCount: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val moulderingCount: Int = 0,
    val idempotentCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "successCount" to successCount,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "moulderingCount" to moulderingCount,
        "idempotentCount" to idempotentCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无藏书」。 */
        val Empty: LibrariumStats = LibrariumStats()
    }
}
