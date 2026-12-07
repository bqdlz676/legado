package io.legado.app.core.host.inkbilberry

/**
 * 扩散曲线统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的事件总数；rejectedCount = 非有限半径 / 负时差 / 未播种推进；
 * clampedCount = 半径越界被钳；grownCount = 成功按 nowMs 推进的次数。空序列记 Empty，不除零。
 */
data class InkbilberryStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val grownCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "grownCount" to grownCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkbilberryStats = InkbilberryStats()
    }
}
