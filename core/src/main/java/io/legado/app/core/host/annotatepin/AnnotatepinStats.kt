package io.legado.app.core.host.annotatepin

/**
 * 标注定位统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；clampedCount = 越界偏移被钳制的次数；
 * paragraphCount = 累计参与定位的段落总数；locateCount = 已处理的定位请求条数。
 */
data class AnnotatepinStats(
    val eventTotal: Int = 0,
    val clampedCount: Int = 0,
    val paragraphCount: Int = 0,
    val locateCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "clampedCount" to clampedCount,
        "paragraphCount" to paragraphCount,
        "locateCount" to locateCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: AnnotatepinStats = AnnotatepinStats()
    }
}
