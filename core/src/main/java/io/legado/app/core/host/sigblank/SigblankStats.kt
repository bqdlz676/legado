package io.legado.app.core.host.sigblank

/**
 * 折标空态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * blankCount = 累计落入三类空态的批次；sigZeroCount = 帖号为零次数；
 * pagesZeroCount = 页数为零次数；heightBadCount = 页高非法次数；
 * inspectTotal = 累计检视的批次。
 */
data class SigblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val blankCount: Int = 0,
    val sigZeroCount: Int = 0,
    val pagesZeroCount: Int = 0,
    val heightBadCount: Int = 0,
    val inspectTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "blankCount" to blankCount,
        "sigZeroCount" to sigZeroCount,
        "pagesZeroCount" to pagesZeroCount,
        "heightBadCount" to heightBadCount,
        "inspectTotal" to inspectTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SigblankStats = SigblankStats()
    }
}
