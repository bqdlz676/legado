package io.legado.app.core.host.typescale

/**
 * 字号分级统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 就绪次数 = 基准字号与档位均在舒适区间的评估次数；
 * - 降级次数 = 基准字号落在边缘区间的评估次数；
 * - 失败次数 = 档位越界或基准字号非法的评估次数；
 * - 复位次数 = Reset 事件累计。
 */
data class TypescaleStats(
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
        val Empty: TypescaleStats = TypescaleStats()
    }
}
