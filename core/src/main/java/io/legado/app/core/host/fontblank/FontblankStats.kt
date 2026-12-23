package io.legado.app.core.host.fontblank

/**
 * 字号空态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；字号超界数；屏宽过窄数；
 * 设置损坏数；正常数；兜底数 = 触发回退档位次数；非法数 = 入参不合法次数；
 * 拒收数 = 负值等被拒收次数。
 */
data class FontblankStats(
    val eventTotal: Int = 0,
    val sizeOORCount: Int = 0,
    val narrowCount: Int = 0,
    val corruptCount: Int = 0,
    val readyCount: Int = 0,
    val fallbackCount: Int = 0,
    val invalidCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "sizeOORCount" to sizeOORCount,
        "narrowCount" to narrowCount,
        "corruptCount" to corruptCount,
        "readyCount" to readyCount,
        "fallbackCount" to fallbackCount,
        "invalidCount" to invalidCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FontblankStats = FontblankStats()
    }
}
