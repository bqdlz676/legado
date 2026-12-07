package io.legado.app.core.host.ringspiral

/**
 * 环距展开统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；measureCount = 已处理的展开请求；
 * reduceCount = 判定需减环的次数；emptyCount = 落空态次数；invalidCount = 非法请求次数；
 * degradedCount = 降级处置次数；ringsSum / diameterSum = 累计环数与外径；lastMs = 最近事件入参时间戳。
 */
data class SpiralStats(
    val eventTotal: Int = 0,
    val measureCount: Int = 0,
    val reduceCount: Int = 0,
    val emptyCount: Int = 0,
    val invalidCount: Int = 0,
    val degradedCount: Int = 0,
    val ringsSum: Int = 0,
    val diameterSum: Int = 0,
    val lastMs: Long = 0L,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "eventTotal" to eventTotal,
        "measureCount" to measureCount,
        "reduceCount" to reduceCount,
        "emptyCount" to emptyCount,
        "invalidCount" to invalidCount,
        "degradedCount" to degradedCount,
        "ringsSum" to ringsSum,
        "diameterSum" to diameterSum,
        "lastMs" to lastMs,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SpiralStats = SpiralStats()
    }
}
