package io.legado.app.core.host.butterblank

/**
 * 空态收口统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 三类空态累计次数；degradedCount = 脉数暂缺降级次数；
 * spanZeroCount / veinIllegalCount / widthZeroCount = 三类空态各自计数。
 */
data class ButterblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val spanZeroCount: Int = 0,
    val veinIllegalCount: Int = 0,
    val widthZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "spanZeroCount" to spanZeroCount,
        "veinIllegalCount" to veinIllegalCount,
        "widthZeroCount" to widthZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ButterblankStats = ButterblankStats()
    }
}
