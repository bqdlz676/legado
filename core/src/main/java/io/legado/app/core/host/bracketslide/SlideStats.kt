package io.legado.app.core.host.bracketslide

/**
 * 滑轨统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每条事件；slideCount = 可正常滑行的次数；
 * stuckCount = 卡顿（位移 <1）次数；issueCount = 已知非法/空态次数；
 * invalidCount = 未识别分类次数；lastDisplacement = 最近一次位移量；
 * lastRemaining = 最近一次剩余行程；lastTextKey = 最近一次文案键。
 */
data class SlideStats(
    val eventTotal: Int = 0,
    val slideCount: Int = 0,
    val stuckCount: Int = 0,
    val issueCount: Int = 0,
    val invalidCount: Int = 0,
    val lastDisplacement: Int = 0,
    val lastRemaining: Int = 0,
    val lastTextKey: String = "",
) {

    /** 只读快照：计数键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "slideCount" to slideCount,
        "stuckCount" to stuckCount,
        "issueCount" to issueCount,
        "invalidCount" to invalidCount,
        "lastDisplacement" to lastDisplacement,
        "lastRemaining" to lastRemaining,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SlideStats = SlideStats()
    }
}
