package io.legado.app.core.host.silverblank

/**
 * 烫银边线·空态分诊统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一次 diagnose；就绪数 = 进入 Ready；
 * 降级数 = 进入 Degraded；空态数 = 进入 Empty；失败数 = 进入 Failed；
 * 线距非法数 / 版心为 0 数 / 转折为 0 数 分别累计三种空态。
 */
data class SilverBlankStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val gapInvalidCount: Int = 0,
    val widthZeroCount: Int = 0,
    val turnZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "gapInvalidCount" to gapInvalidCount,
        "widthZeroCount" to widthZeroCount,
        "turnZeroCount" to turnZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SilverBlankStats = SilverBlankStats()
    }
}
