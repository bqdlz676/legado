package io.legado.app.core.host.lockverify

/**
 * 手势比对统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 各类结构/序列拒绝；
 * 非法数 = 连续失败达上限进入锁定；成功数 = 被接受并改了状态；
 * 通过数 = 比对一致；不一致数 = 比对被否（含结构拒绝）。
 */
data class LockverifyStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val successCount: Int = 0,
    val matchedCount: Int = 0,
    val mismatchCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "successCount" to successCount,
        "matchedCount" to matchedCount,
        "mismatchCount" to mismatchCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LockverifyStats = LockverifyStats()
    }
}
