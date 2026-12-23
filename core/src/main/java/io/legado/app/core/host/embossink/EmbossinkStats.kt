package io.legado.app.core.host.embossink

/**
 * 上墨统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数；正常数；溢墨数；墨枯数；墨量越界数；凸高越界数；
 * 空墨数；非法数；拒收数；兜底数。
 */
data class InkStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val overflowCount: Int = 0,
    val lowCount: Int = 0,
    val inkOutCount: Int = 0,
    val reliefOutCount: Int = 0,
    val emptyCount: Int = 0,
    val invalidCount: Int = 0,
    val rejectedCount: Int = 0,
    val fallbackCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "overflowCount" to overflowCount,
        "lowCount" to lowCount,
        "inkOutCount" to inkOutCount,
        "reliefOutCount" to reliefOutCount,
        "emptyCount" to emptyCount,
        "invalidCount" to invalidCount,
        "rejectedCount" to rejectedCount,
        "fallbackCount" to fallbackCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkStats = InkStats()
    }
}
