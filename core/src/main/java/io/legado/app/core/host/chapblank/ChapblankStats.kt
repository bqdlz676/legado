package io.legado.app.core.host.chapblank

/**
 * 章节过渡空态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；durationBlankCount = 时长空态命中次数；
 * canvasBlankCount = 画布空态命中次数；rangeBlankCount = 进度空态命中次数；
 * clearedCount = 空态被消除次数；blankTotal = 累计登记过的空态条数。
 */
data class ChapblankStats(
    val eventTotal: Int = 0,
    val durationBlankCount: Int = 0,
    val canvasBlankCount: Int = 0,
    val rangeBlankCount: Int = 0,
    val clearedCount: Int = 0,
    val blankTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "durationBlankCount" to durationBlankCount,
        "canvasBlankCount" to canvasBlankCount,
        "rangeBlankCount" to rangeBlankCount,
        "clearedCount" to clearedCount,
        "blankTotal" to blankTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ChapblankStats = ChapblankStats()
    }
}
