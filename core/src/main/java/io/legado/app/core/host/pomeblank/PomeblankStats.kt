package io.legado.app.core.host.pomeblank

/**
 * 石榴纹空态归因统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 命中空态次数；diameterZeroCount = 果径为零次数；
 * seedZeroCount = 籽数为零次数；widthInvalidCount = 本宽为零次数。
 */
data class PomeblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val diameterZeroCount: Int = 0,
    val seedZeroCount: Int = 0,
    val widthInvalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "diameterZeroCount" to diameterZeroCount,
        "seedZeroCount" to seedZeroCount,
        "widthInvalidCount" to widthInvalidCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PomeblankStats = PomeblankStats()
    }
}
