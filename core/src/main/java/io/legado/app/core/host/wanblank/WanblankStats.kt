package io.legado.app.core.host.wanblank

/**
 * 万字空态归因统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 命中空态次数；cellZeroCount = 单元为零次数；
 * strokeInvalidCount = 线宽非法次数；sideZeroCount = 边长为零次数。
 */
data class WanblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val cellZeroCount: Int = 0,
    val strokeInvalidCount: Int = 0,
    val sideZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "cellZeroCount" to cellZeroCount,
        "strokeInvalidCount" to strokeInvalidCount,
        "sideZeroCount" to sideZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WanblankStats = WanblankStats()
    }
}
