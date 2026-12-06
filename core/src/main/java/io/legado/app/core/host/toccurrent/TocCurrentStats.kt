package io.legado.app.core.host.toccurrent

/**
 * 当前章定位统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount 本包语义下恒为 0，保留字段位
 * 以对齐三包统计契约；invalidCount = 点选不存在 id 的次数；clampedCount = 下标或比例
 * 被钳制的次数；dedupedCount = 重复 id 被合并丢弃的章节数；degradedCount = 本轮数据
 * 被降级（章节缺失或 id 重复）的事件次数。
 */
data class TocCurrentStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val dedupedCount: Int = 0,
    val degradedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "dedupedCount" to dedupedCount,
        "degradedCount" to degradedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TocCurrentStats = TocCurrentStats()
    }
}
