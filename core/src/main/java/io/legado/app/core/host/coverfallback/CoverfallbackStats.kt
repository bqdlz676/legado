package io.legado.app.core.host.coverfallback

/**
 * 占位降级统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐四包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - readyCount = 常规裁决出占位参数的次数；
 * - degradedCount = 超长书名折字降级的次数；
 * - emptyCount = 书名空白的裁决次数；
 * - failedCount = 基准字号非法的裁决次数；
 * - cjkCount = 首字属 CJK 档位的裁决次数，供字形台账核对。
 */
data class CoverfallbackStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val cjkCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "cjkCount" to cjkCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CoverfallbackStats = CoverfallbackStats()
    }
}
