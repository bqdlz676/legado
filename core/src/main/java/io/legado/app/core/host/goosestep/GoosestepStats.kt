package io.legado.app.core.host.goosestep

/**
 * 雁距测算统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 雁宽或雁距为零的空态次数；overlapCount = 累计判重叠次数；
 * gapTotal = 累计参与测算的雁距；widthTotal = 累计参与测算的雁宽。
 */
data class GoosestepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val overlapCount: Int = 0,
    val gapTotal: Int = 0,
    val widthTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "overlapCount" to overlapCount,
        "gapTotal" to gapTotal,
        "widthTotal" to widthTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GoosestepStats = GoosestepStats()
    }
}
