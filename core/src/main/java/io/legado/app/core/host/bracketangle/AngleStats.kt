package io.legado.app.core.host.bracketangle

/**
 * 倾角统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每条事件；stableCount = 倾角平稳次数；
 * tippingCount = 超倾角倾倒风险次数；issueCount = 已知非法/空态次数；
 * invalidCount = 未识别分类次数；lastAngle = 最近一次倾角；lastTextKey = 最近一次文案键。
 */
data class AngleStats(
    val eventTotal: Int = 0,
    val stableCount: Int = 0,
    val tippingCount: Int = 0,
    val issueCount: Int = 0,
    val invalidCount: Int = 0,
    val lastAngle: Int = 0,
    val lastTextKey: String = "",
) {

    /** 只读快照：计数键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "stableCount" to stableCount,
        "tippingCount" to tippingCount,
        "issueCount" to issueCount,
        "invalidCount" to invalidCount,
        "lastAngle" to lastAngle,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: AngleStats = AngleStats()
    }
}
