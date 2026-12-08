package io.legado.app.core.host.ringfade

/**
 * 压深递减统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；castCount = 已处理的排布请求；
 * thinCount = 末环压深不足的次数；emptyCount = 落空态次数；invalidCount = 非法请求次数；
 * degradedCount = 降级处置次数；depthSum / ringSum = 累计首压深与环数；lastMs = 最近事件入参时间戳。
 */
data class FadeStats(
    val eventTotal: Int = 0,
    val castCount: Int = 0,
    val thinCount: Int = 0,
    val emptyCount: Int = 0,
    val invalidCount: Int = 0,
    val degradedCount: Int = 0,
    val depthSum: Int = 0,
    val ringSum: Int = 0,
    val lastMs: Long = 0L,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "eventTotal" to eventTotal,
        "castCount" to castCount,
        "thinCount" to thinCount,
        "emptyCount" to emptyCount,
        "invalidCount" to invalidCount,
        "degradedCount" to degradedCount,
        "depthSum" to depthSum,
        "ringSum" to ringSum,
        "lastMs" to lastMs,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FadeStats = FadeStats()
    }
}
