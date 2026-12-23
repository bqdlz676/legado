package io.legado.app.core.host.reviewthread

/**
 * 楼层还原统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 重复数 = 同 id 二次及以上出现被剔除的条数（判据⑤）；
 * - 孤根数 = 引用未知父帖按根落位的节点数（判据④）；
 * - 环数 = 父链成环被打断落根的节点数；
 * - 成功数 = 进入森林的节点数；
 * - 复位数 = Reset 事件条数。
 */
data class ReviewthreadStats(
    val eventTotal: Int = 0,
    val duplicateCount: Int = 0,
    val orphanCount: Int = 0,
    val cycleCount: Int = 0,
    val successCount: Int = 0,
    val resetCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "duplicateCount" to duplicateCount,
        "orphanCount" to orphanCount,
        "cycleCount" to cycleCount,
        "successCount" to successCount,
        "resetCount" to resetCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReviewthreadStats = ReviewthreadStats()
    }
}
