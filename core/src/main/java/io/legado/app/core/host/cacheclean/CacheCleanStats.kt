package io.legado.app.core.host.cacheclean

/**
 * 缓存清理统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = 非扫描态启动清理、非清理中回报进度等被拒收事件；
 * - 非法数 = 负字节回报；
 * - 保护跳过数 = 保护类目被点选后跳过的条目数；
 * - 钳制数 = 回收字节超出可清总和被钳到上限的次数；
 * - 空清数 = 可清总和为 0 直接完成的次数。
 * 本包无去重支路，对应语义不设字段。
 */
data class CacheCleanStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val skippedProtectedCount: Int = 0,
    val clampedCount: Int = 0,
    val emptyCleanCount: Int = 0,
) {

    /** 累计计数回拷；只读快照之外的唯一变更入口。 */
    fun copy(
        eventTotal: Int = this.eventTotal,
        rejectedCount: Int = this.rejectedCount,
        invalidCount: Int = this.invalidCount,
        skippedProtectedCount: Int = this.skippedProtectedCount,
        clampedCount: Int = this.clampedCount,
        emptyCleanCount: Int = this.emptyCleanCount,
    ): CacheCleanStats = CacheCleanStats(
        eventTotal = eventTotal,
        rejectedCount = rejectedCount,
        invalidCount = invalidCount,
        skippedProtectedCount = skippedProtectedCount,
        clampedCount = clampedCount,
        emptyCleanCount = emptyCleanCount,
    )

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "skippedProtectedCount" to skippedProtectedCount,
        "clampedCount" to clampedCount,
        "emptyCleanCount" to emptyCleanCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CacheCleanStats = CacheCleanStats()
    }
}
