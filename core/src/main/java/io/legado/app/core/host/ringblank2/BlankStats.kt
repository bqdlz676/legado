package io.legado.app.core.host.ringblank2

/**
 * 空态文案统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；surveyCount = 已处理的排查请求；
 * blankCount = 命中三空态的次数；readyCount = 参数齐备次数；invalidCount = 非法请求次数；
 * lastMs = 最近事件入参时间戳。
 */
data class BlankStats(
    val eventTotal: Int = 0,
    val surveyCount: Int = 0,
    val blankCount: Int = 0,
    val readyCount: Int = 0,
    val invalidCount: Int = 0,
    val lastMs: Long = 0L,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "eventTotal" to eventTotal,
        "surveyCount" to surveyCount,
        "blankCount" to blankCount,
        "readyCount" to readyCount,
        "invalidCount" to invalidCount,
        "lastMs" to lastMs,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BlankStats = BlankStats()
    }
}
