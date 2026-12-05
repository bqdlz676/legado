package io.legado.app.core.host.goldleaf

/**
 * 金箔贴面统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = Failed 挡回；
 * 非法数 = 区域名不在白名单回落标题；钳制数 = 损耗度越界被钳回；
 * 回绕数 = 光照角度越界按取模回绕；空箔数 = 收到空清单；
 * 成功数 = 被接受并改了状态的事件。
 */
data class GoldleafStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val wrappedCount: Int = 0,
    val emptyCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "wrappedCount" to wrappedCount,
        "emptyCount" to emptyCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GoldleafStats = GoldleafStats()
    }
}
