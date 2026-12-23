package io.legado.app.core.host.curlblank

/**
 * 螭龙卷身空态归因统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 空态命中次数；readyCount = 全部合法次数；bodyZeroCount = 身长为零次数；
 * coilZeroCount = 卷数为零次数；widthInvalidCount = 线宽非法次数。
 */
data class CurlblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val readyCount: Int = 0,
    val bodyZeroCount: Int = 0,
    val coilZeroCount: Int = 0,
    val widthInvalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "readyCount" to readyCount,
        "bodyZeroCount" to bodyZeroCount,
        "coilZeroCount" to coilZeroCount,
        "widthInvalidCount" to widthInvalidCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CurlblankStats = CurlblankStats()
    }
}
