package io.legado.app.core.host.embossstroke

/**
 * 笔画压深统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数；正常数；糊笔数；立体过高数；笔宽越界数；压深越界数；
 * 空笔画数；非法数；拒收数；兜底数。
 */
data class StrokeStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val blurCount: Int = 0,
    val tallCount: Int = 0,
    val strokeOutCount: Int = 0,
    val depthOutCount: Int = 0,
    val emptyCount: Int = 0,
    val invalidCount: Int = 0,
    val rejectedCount: Int = 0,
    val fallbackCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "blurCount" to blurCount,
        "tallCount" to tallCount,
        "strokeOutCount" to strokeOutCount,
        "depthOutCount" to depthOutCount,
        "emptyCount" to emptyCount,
        "invalidCount" to invalidCount,
        "rejectedCount" to rejectedCount,
        "fallbackCount" to fallbackCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: StrokeStats = StrokeStats()
    }
}
