package io.legado.app.core.host.restoreprogress

/**
 * 恢复进度统计快照（只读累计，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 进度回退、失败未处理时推进被拒；
 * 非法数 = 进度为 NaN 等非法输入；钳制数 = 进度越出 [0,1] 被钳；
 * 耗尽数 = 重试达上限后再试被拒；完成数 = VERIFY 完成收口；成功数 = 被接受并改了状态的事件。
 * 本包无逐出 / 覆盖 / 兜底子集，对应键位恒为 0，保留字段位以对齐契约。
 */
data class RestoreProgressStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val exhaustedCount: Int = 0,
    val finishedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "exhaustedCount" to exhaustedCount,
        "finishedCount" to finishedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RestoreProgressStats = RestoreProgressStats()
    }
}
