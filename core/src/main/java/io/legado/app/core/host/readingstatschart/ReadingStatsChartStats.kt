package io.legado.app.core.host.readingstatschart

/**
 * 阅读时长统计图统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = DataMissing 等落 Failed 的事件；
 * - 非法数 = minutes 为负或 dayIndex 为负被兜底的记录条数（判据②）；
 * - 补桶数 = 源记录未覆盖、被补 0 的桶次（判据①）；
 * - 防除零数 = 聚合后全 0、maxMinutes 兜底置 1 的次数（判据③）；
 * - 合并数 = 同 dayIndex 重复点先求和的额外记录条数（判据④）；
 * - 成功数 = 被接受并改了状态的事件。
 * 本包无跳过 / 钳制支路，对应字段位不设。
 */
data class ReadingStatsChartStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val paddedCount: Int = 0,
    val guardCount: Int = 0,
    val mergedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "paddedCount" to paddedCount,
        "guardCount" to guardCount,
        "mergedCount" to mergedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无入账」。 */
        val Empty: ReadingStatsChartStats = ReadingStatsChartStats()
    }
}
