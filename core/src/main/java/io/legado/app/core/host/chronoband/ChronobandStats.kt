package io.legado.app.core.host.chronoband

/**
 * 时间轴分段统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 几何非法（起止倒置 / 屏宽
 * 过小）与源缺失被记非法的次数；thinnedCount = 标签过密被抽掉的刻度条数；
 * rejectedCount 本包无拒收支路，恒为 0；dedupedCount 本包无去重支路，恒为 0；
 * clampedCount = 坐标被夹紧出界的次数。
 */
data class ChronobandStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val thinnedCount: Int = 0,
    val rejectedCount: Int = 0,
    val dedupedCount: Int = 0,
    val clampedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "thinnedCount" to thinnedCount,
        "rejectedCount" to rejectedCount,
        "dedupedCount" to dedupedCount,
        "clampedCount" to clampedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ChronobandStats = ChronobandStats()
    }
}
