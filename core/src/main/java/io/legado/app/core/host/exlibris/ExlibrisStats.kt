package io.legado.app.core.host.exlibris

/**
 * 贴附度量统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 负尺寸 / Failed 挡回；
 * 缩印数 = 票大过版心被按比例缩印的批次；钳制数 = 内边距越界被钳回；
 * 空票数 = 票或版心尺寸为 0 的批次；成功数 = 被接受并改了状态的事件。
 */
data class ExlibrisStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val shrunkCount: Int = 0,
    val clampedCount: Int = 0,
    val emptyCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "shrunkCount" to shrunkCount,
        "clampedCount" to clampedCount,
        "emptyCount" to emptyCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ExlibrisStats = ExlibrisStats()
    }
}
