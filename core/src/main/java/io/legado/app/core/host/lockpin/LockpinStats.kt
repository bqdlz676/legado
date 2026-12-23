package io.legado.app.core.host.lockpin

/**
 * 口令校验统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 结构 / 比对拒绝；
 * 非法数 = 连续失败达上限进入锁定；弱口令数 = 命中全同 / 顺子模式；
 * 成功数 = 被接受并改了状态；通过数 = 比对一致；不一致数 = 比对被否。
 */
data class LockpinStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val weakCount: Int = 0,
    val successCount: Int = 0,
    val matchedCount: Int = 0,
    val mismatchCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "weakCount" to weakCount,
        "successCount" to successCount,
        "matchedCount" to matchedCount,
        "mismatchCount" to mismatchCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LockpinStats = LockpinStats()
    }
}
