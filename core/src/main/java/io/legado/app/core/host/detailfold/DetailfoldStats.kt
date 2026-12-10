package io.legado.app.core.host.detailfold

/**
 * 段落折叠统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒入数 = 非法总数 / Failed 态挡回；
 * 非法数 = 不变量失守；成功数 = 被接受并改了状态的事件；钳制数 = 预算越界被钳回；
 * 展开数 = 一次展开全部被接受；折叠段次 = 累计处于折叠的段落数。
 */
data class DetailfoldStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    /** 非法不变量失守计数（预留，尚未接线：当前 reject 只累加 rejectedCount）。 */
    val invalidCount: Int = 0,
    val successCount: Int = 0,
    val clampedCount: Int = 0,
    val expandedCount: Int = 0,
    val foldedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "successCount" to successCount,
        "clampedCount" to clampedCount,
        "expandedCount" to expandedCount,
        "foldedCount" to foldedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DetailfoldStats = DetailfoldStats()
    }
}
