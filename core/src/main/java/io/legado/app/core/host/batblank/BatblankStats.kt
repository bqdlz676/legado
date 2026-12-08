package io.legado.app.core.host.batblank

/**
 * 蝠纹空态归因统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 命中空态次数；spanZeroCount = 翼展为零次数；
 * foldInvalidCount = 折数为零次数；pitchZeroCount = 间距为零次数。
 */
data class BatblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val spanZeroCount: Int = 0,
    val foldInvalidCount: Int = 0,
    val pitchZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "spanZeroCount" to spanZeroCount,
        "foldInvalidCount" to foldInvalidCount,
        "pitchZeroCount" to pitchZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BatblankStats = BatblankStats()
    }
}
