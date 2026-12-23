package io.legado.app.core.host.exlibpos

/**
 * 票位度量统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 负尺寸 / Failed 挡回；
 * 撞区数 = 票身纵段压入文字区的批次；钳制数 = 票位比例越界被钳回；
 * 空位数 = 书脊厚度或票高为 0 的批次；成功数 = 被接受并改了状态的事件。
 */
data class ExlibposStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val conflictCount: Int = 0,
    val clampedCount: Int = 0,
    val emptyCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "conflictCount" to conflictCount,
        "clampedCount" to clampedCount,
        "emptyCount" to emptyCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ExlibposStats = ExlibposStats()
    }
}
