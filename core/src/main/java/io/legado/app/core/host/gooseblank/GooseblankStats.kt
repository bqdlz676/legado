package io.legado.app.core.host.gooseblank

/**
 * 空态巡检统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 三种空态命中次数；singleCount = 单雁提示次数；inspectTotal = 累计巡检项数。
 */
data class GooseblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val singleCount: Int = 0,
    val inspectTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "singleCount" to singleCount,
        "inspectTotal" to inspectTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GooseblankStats = GooseblankStats()
    }
}
