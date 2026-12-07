package io.legado.app.core.host.thumbgrip

/**
 * 抓取拖动统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 配置非法次数；
 * outsideCount = 滑块宽度之外按下次数；dragCount = 拖动取样次数；snapCount = 回弹吸附次数。
 */
data class ThumbgripStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val outsideCount: Int = 0,
    val dragCount: Int = 0,
    val snapCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "outsideCount" to outsideCount,
        "dragCount" to dragCount,
        "snapCount" to snapCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ThumbgripStats = ThumbgripStats()
    }
}
