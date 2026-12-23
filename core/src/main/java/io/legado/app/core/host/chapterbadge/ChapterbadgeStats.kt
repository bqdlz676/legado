package io.legado.app.core.host.chapterbadge

/**
 * 章节徽标统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 非法数 = status 不在三档内回落 "未读"；批注数 = annotated=true 的徽记条数；
 * 平票数 = 最高票数被两档及以上平分；丢弃数 = index <0 被剔除的条数；
 * 裁减数 = 徽记超 300 条后被丢掉的条数；成功数 = 被接受并改了状态的事件。
 */
data class ChapterbadgeStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val annotatedCount: Int = 0,
    val tieCount: Int = 0,
    val droppedCount: Int = 0,
    val trimmedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "annotatedCount" to annotatedCount,
        "tieCount" to tieCount,
        "droppedCount" to droppedCount,
        "trimmedCount" to trimmedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ChapterbadgeStats = ChapterbadgeStats()
    }
}
