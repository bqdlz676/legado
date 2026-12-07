package io.legado.app.core.host.warmwin

/**
 * 预热窗口统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 解析数 = 被接受并改了状态的 Resolve 事件；
 * - 夹紧数 = 当前章原始值越界被夹紧的次数；
 * - 截臂数 = 单侧臂长超出硬上限被截短的次数；
 * - 空窗口数 = 解析后无任何候选章的次数（如单章书）；
 * - 拒数 = 章节总数或臂长非法被挡回的次数；
 * - 去重条数 = 展开候选中被重复丢弃的累计条数。
 */
data class WarmwinStats(
    val eventTotal: Int = 0,
    val resolvedCount: Int = 0,
    val clampedCount: Int = 0,
    val clippedCount: Int = 0,
    val emptyCount: Int = 0,
    val rejectedCount: Int = 0,
    val dedupCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "resolvedCount" to resolvedCount,
        "clampedCount" to clampedCount,
        "clippedCount" to clippedCount,
        "emptyCount" to emptyCount,
        "rejectedCount" to rejectedCount,
        "dedupCount" to dedupCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WarmwinStats = WarmwinStats()
    }
}
