package io.legado.app.core.host.embosschar

/**
 * 压凸字排版统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；合身数；需换行数；字号越界数；
 * 版心过窄数；空文本数；非法数；拒收数；兜底数 = 触发回退档位次数。
 */
data class CharStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val wrapCount: Int = 0,
    val sizeOORCount: Int = 0,
    val narrowCount: Int = 0,
    val emptyCount: Int = 0,
    val invalidCount: Int = 0,
    val rejectedCount: Int = 0,
    val fallbackCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "wrapCount" to wrapCount,
        "sizeOORCount" to sizeOORCount,
        "narrowCount" to narrowCount,
        "emptyCount" to emptyCount,
        "invalidCount" to invalidCount,
        "rejectedCount" to rejectedCount,
        "fallbackCount" to fallbackCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CharStats = CharStats()
    }
}
