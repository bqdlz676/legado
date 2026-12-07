package io.legado.app.core.host.inlayglue

/**
 * 配胶统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - eventTotal = Host 收到的每一次配胶查询；
 * - readyCount = 密度未溢胶的批次；
 * - degradedCount = 溢胶批次；
 * - emptyCount = 胶量为零的批次；
 * - failedCount = 胶量/面积非法的批次；
 * - overflowCount = 触发溢胶标记的批次，与 degradedCount 同口径；
 * - totalGlue / totalArea = 胶量与面积累计，供台账核对平均密度。
 */
data class InlayglueStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val overflowCount: Int = 0,
    val totalGlue: Int = 0,
    val totalArea: Int = 0,
) {

    /** 累计平均密度：面积累计为零时返回 0，不做除零兜底之外的推断。 */
    fun averageDensity(): Int = if (totalArea > 0) totalGlue / totalArea else 0

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "overflowCount" to overflowCount,
        "totalGlue" to totalGlue,
        "totalArea" to totalArea,
        "averageDensity" to averageDensity(),
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InlayglueStats = InlayglueStats()
    }
}
