package io.legado.app.core.host.scaleshift

/**
 * 错位装配统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 非法入参次数；
 * emptyCount = 鳞径或行数为零的空态次数；overlapCount = 重叠次数；
 * rowTotal = 累计参与装配的行数；offsetTotal = 累计实际偏移量。
 */
data class ScaleshiftStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val overlapCount: Int = 0,
    val rowTotal: Int = 0,
    val offsetTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "overlapCount" to overlapCount,
        "rowTotal" to rowTotal,
        "offsetTotal" to offsetTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ScaleshiftStats = ScaleshiftStats()
    }
}
