package io.legado.app.core.host.shelfdivider

/**
 * 书架隔板统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = groups ≤ 1 / Failed 挡回；
 * 丢弃数 = afterIndex 越界；钳制数 = 厚度越界被钳回；
 * 减薄数 = 折叠态隔板；去重数 = 同 afterIndex 重复；
 * 成功数 = 被接受并改了状态的事件。
 */
data class ShelfdividerStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val droppedCount: Int = 0,
    val clampedCount: Int = 0,
    val thinnedCount: Int = 0,
    val dedupedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "droppedCount" to droppedCount,
        "clampedCount" to clampedCount,
        "thinnedCount" to thinnedCount,
        "dedupedCount" to dedupedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShelfdividerStats = ShelfdividerStats()
    }
}
