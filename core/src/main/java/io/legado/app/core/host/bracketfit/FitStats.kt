package io.legado.app.core.host.bracketfit

/**
 * 配隙统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每条事件；fitCount = 可正常配隙的实测次数；
 * retractCount = 需收档次数；issueCount = 已知非法/空态次数；invalidCount = 未识别分类次数；
 * lastRemainder = 最近一次余隙；lastTextKey = 最近一次文案键，空串表示尚未出文案。
 */
data class FitStats(
    val eventTotal: Int = 0,
    val fitCount: Int = 0,
    val retractCount: Int = 0,
    val issueCount: Int = 0,
    val invalidCount: Int = 0,
    val lastRemainder: Int = 0,
    val lastTextKey: String = "",
) {

    /** 只读快照：计数键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "fitCount" to fitCount,
        "retractCount" to retractCount,
        "issueCount" to issueCount,
        "invalidCount" to invalidCount,
        "lastRemainder" to lastRemainder,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FitStats = FitStats()
    }
}
