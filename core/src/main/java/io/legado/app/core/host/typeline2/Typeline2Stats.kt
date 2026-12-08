package io.legado.app.core.host.typeline2

/**
 * 分行统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 就绪次数 = 倍率与视口均在舒适区间的评估次数；
 * - 降级次数 = 倍率贴边或整页仅一行的评估次数；
 * - 失败次数 = 入参非法或容纳不下一行的评估次数；
 * - 复位次数 = Reset 事件累计。
 */
data class Typeline2Stats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val failedCount: Int = 0,
    val resetCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "failedCount" to failedCount,
        "resetCount" to resetCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: Typeline2Stats = Typeline2Stats()
    }
}
