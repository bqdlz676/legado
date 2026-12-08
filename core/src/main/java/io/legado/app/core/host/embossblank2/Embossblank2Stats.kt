package io.legado.app.core.host.embossblank2

/**
 * 三态空态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数；正常数；字号为 0 数；笔画为 0 数；凸高为 0 数；
 * 非法数；拒收数；兜底数。
 */
data class Blank2Stats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val sizeZeroCount: Int = 0,
    val strokeZeroCount: Int = 0,
    val reliefZeroCount: Int = 0,
    val invalidCount: Int = 0,
    val rejectedCount: Int = 0,
    val fallbackCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "sizeZeroCount" to sizeZeroCount,
        "strokeZeroCount" to strokeZeroCount,
        "reliefZeroCount" to reliefZeroCount,
        "invalidCount" to invalidCount,
        "rejectedCount" to rejectedCount,
        "fallbackCount" to fallbackCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: Blank2Stats = Blank2Stats()
    }
}
