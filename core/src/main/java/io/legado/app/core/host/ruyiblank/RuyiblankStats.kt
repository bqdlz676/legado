package io.legado.app.core.host.ruyiblank

/**
 * 如意云头空态归因统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 命中空态次数；headZeroCount = 云头为零次数；
 * widthInvalidCount = 头宽为零次数；edgeZeroCount = 边宽为零次数。
 */
data class RuyiblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val headZeroCount: Int = 0,
    val widthInvalidCount: Int = 0,
    val edgeZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "headZeroCount" to headZeroCount,
        "widthInvalidCount" to widthInvalidCount,
        "edgeZeroCount" to edgeZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RuyiblankStats = RuyiblankStats()
    }
}
