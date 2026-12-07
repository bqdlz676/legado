package io.legado.app.core.host.importmap

/**
 * 进度映射统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 采样总数 = Host 收到的每一条 Observe；
 * - 低端钳位数 = 偏移 ≤ 0 被钳到 0 的次数；
 * - 高端钳位数 = 偏移 ≥ 总量被钳到 100 的次数；
 * - 回退数 = 偏移小于上一条的非单调次数；
 * - 非法数 = 负偏移、总量非正等非法入参；
 * - 拒收数 = 复位外的异常支路（预留收口）。
 */
data class ImportmapStats(
    val observedCount: Int = 0,
    val clampLowCount: Int = 0,
    val clampHighCount: Int = 0,
    val regressCount: Int = 0,
    val invalidCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "observedCount" to observedCount,
        "clampLowCount" to clampLowCount,
        "clampHighCount" to clampHighCount,
        "regressCount" to regressCount,
        "invalidCount" to invalidCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ImportmapStats = ImportmapStats()
    }
}
