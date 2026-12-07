package io.legado.app.core.host.warmblank

/**
 * 空态统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 无章数 = 命中总章数为 0 空态的次数；
 * - 非法窗口数 = 命中窗口大小非法空态的次数；
 * - 队列空数 = 命中队列已空空态的次数；
 * - 拒数 = 章节总数为负等损坏输入被挡回的次数；
 * - 降级数 = 队列长度为负等口径回退的次数。
 */
data class WarmblankStats(
    val eventTotal: Int = 0,
    val noChapterCount: Int = 0,
    val illegalWindowCount: Int = 0,
    val queueEmptyCount: Int = 0,
    val rejectedCount: Int = 0,
    val degradedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "noChapterCount" to noChapterCount,
        "illegalWindowCount" to illegalWindowCount,
        "queueEmptyCount" to queueEmptyCount,
        "rejectedCount" to rejectedCount,
        "degradedCount" to degradedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WarmblankStats = WarmblankStats()
    }
}
