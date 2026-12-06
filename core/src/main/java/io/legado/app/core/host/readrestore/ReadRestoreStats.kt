package io.legado.app.core.host.readrestore

/**
 * 恢复 / 撤销统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐 §5 三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 栈空撤销、未命中取回；非法数 = 空白书号等非法输入；
 * 去重数 = 同位置连续保存被顶替；逐出数 = 超深度上限丢最旧；清空数 = 切书清栈；
 * 成功数 = 被接受并改了状态的事件。本包无钳制支路。
 */
data class ReadRestoreStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val dedupedCount: Int = 0,
    val evictedCount: Int = 0,
    val clearedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "dedupedCount" to dedupedCount,
        "evictedCount" to evictedCount,
        "clearedCount" to clearedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadRestoreStats = ReadRestoreStats()
    }
}
