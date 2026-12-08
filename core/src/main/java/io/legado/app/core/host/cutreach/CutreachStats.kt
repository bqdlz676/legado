package io.legado.app.core.host.cutreach

/**
 * 拇指可达统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 总宽或档数为零的空态次数；overlapCount = 相邻档重叠次数；
 * okCount = 间隙达标的次数；reachTotal = 累计估算出的可触宽。
 */
data class CutreachStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val overlapCount: Int = 0,
    val okCount: Int = 0,
    val reachTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "overlapCount" to overlapCount,
        "okCount" to okCount,
        "reachTotal" to reachTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CutreachStats = CutreachStats()
    }
}
