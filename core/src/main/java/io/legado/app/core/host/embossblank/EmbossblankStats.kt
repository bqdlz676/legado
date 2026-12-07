package io.legado.app.core.host.embossblank

/**
 * 压花空态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * blankDepthZero = 深度为 0 次数；blankPatternEmpty = 图案为空次数；
 * blankFrameSmall = 版心过小次数；viableCount = 可继续压花次数。
 */
data class EmbossblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val blankDepthZero: Int = 0,
    val blankPatternEmpty: Int = 0,
    val blankFrameSmall: Int = 0,
    val viableCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "blankDepthZero" to blankDepthZero,
        "blankPatternEmpty" to blankPatternEmpty,
        "blankFrameSmall" to blankFrameSmall,
        "viableCount" to viableCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: EmbossblankStats = EmbossblankStats()
    }
}
