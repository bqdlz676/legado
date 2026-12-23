package io.legado.app.core.host.coverfit

/**
 * 裁切适配统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐四包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - coverCount = 走居中裁切填满路径的查询次数；
 * - containCount = 走整图装入留边路径的查询次数；
 * - upscaleCount = 结果缩放比超过 1000、发生放大拉伸的查询次数；
 * - failedCount = 边长非法或裁切矩形越界的查询次数；
 * - rejectedCount = 复位等无结论事件之外、被拒收的事件次数（预留观测位）。
 */
data class CoverfitStats(
    val eventTotal: Int = 0,
    val coverCount: Int = 0,
    val containCount: Int = 0,
    val upscaleCount: Int = 0,
    val failedCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "coverCount" to coverCount,
        "containCount" to containCount,
        "upscaleCount" to upscaleCount,
        "failedCount" to failedCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CoverfitStats = CoverfitStats()
    }
}
