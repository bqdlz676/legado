package io.legado.app.core.host.sealribbon

/**
 * 印绶统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 未悬挂解绶 / 非正时长计数 / Failed 挡回；
 * 钳制数 = 重量越界被钳回；空转数 = 未悬挂时收到 Tick；
 * 解绶数 = Unhang 清零时长保留重量；成功数 = 被接受并改了状态的事件。
 */
data class SealribbonStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val noopCount: Int = 0,
    val unhungCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "noopCount" to noopCount,
        "unhungCount" to unhungCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SealribbonStats = SealribbonStats()
    }
}
