package io.legado.app.core.host.ringstep

/**
 * 环阶间隙统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；traceCount = 已处理的测算请求；
 * stuckCount = 判定粘连的次数；emptyCount = 落空态次数；invalidCount = 非法请求次数；
 * degradedCount = 降级处置次数；spacingSum / widthSum = 累计环距与线宽；lastMs = 最近事件入参时间戳。
 */
data class StepStats(
    val eventTotal: Int = 0,
    val traceCount: Int = 0,
    val stuckCount: Int = 0,
    val emptyCount: Int = 0,
    val invalidCount: Int = 0,
    val degradedCount: Int = 0,
    val spacingSum: Int = 0,
    val widthSum: Int = 0,
    val lastMs: Long = 0L,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "eventTotal" to eventTotal,
        "traceCount" to traceCount,
        "stuckCount" to stuckCount,
        "emptyCount" to emptyCount,
        "invalidCount" to invalidCount,
        "degradedCount" to degradedCount,
        "spacingSum" to spacingSum,
        "widthSum" to widthSum,
        "lastMs" to lastMs,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: StepStats = StepStats()
    }
}
