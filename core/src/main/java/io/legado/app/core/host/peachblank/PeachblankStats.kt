package io.legado.app.core.host.peachblank

/**
 * 桃纹压印空态归因统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 非法入参次数；
 * emptyCount = 命中空态次数；readyCount = 无空态次数；
 * widthZeroCount = 果宽为零次数；heightIllegalCount = 果高非法次数；countZeroCount = 桃数为零次数。
 */
data class PeachblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val readyCount: Int = 0,
    val widthZeroCount: Int = 0,
    val heightIllegalCount: Int = 0,
    val countZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "readyCount" to readyCount,
        "widthZeroCount" to widthZeroCount,
        "heightIllegalCount" to heightIllegalCount,
        "countZeroCount" to countZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PeachblankStats = PeachblankStats()
    }
}
