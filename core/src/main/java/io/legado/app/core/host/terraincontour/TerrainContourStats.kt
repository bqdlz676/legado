package io.legado.app.core.host.terraincontour

/**
 * 等高线统计快照（只读累计，不参与状态判定）。
 *
 * 口径（本包子集）：
 * - eventTotal：Host 收到的每一条事件；
 * - rejectedCount：被拒绝的事件次数；
 * - clampedCount：密度越界被钳制到 [0,1] 的次数；
 * - dedupedCount：重复海拔被去重丢弃的条数；
 * - invalidCount：海拔无匹配的切换次数；
 * - appliedCount：成功落账的层级 / 密度变更次数。
 */
data class TerrainContourStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val dedupedCount: Int = 0,
    val invalidCount: Int = 0,
    val appliedCount: Int = 0,
) {

    /** 只读快照：键名稳定，不随实现漂移。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "dedupedCount" to dedupedCount,
        "invalidCount" to invalidCount,
        "appliedCount" to appliedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TerrainContourStats = TerrainContourStats()
    }
}
