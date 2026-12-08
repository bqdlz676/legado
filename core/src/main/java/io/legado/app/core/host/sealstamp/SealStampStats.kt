package io.legado.app.core.host.sealstamp

/**
 * 落章统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = Failed 态挡回的事件；
 * invalidCount = 进度 / 边长 / 墨量非法次数；clampedCount = 越界夹紧次数；
 * completedCount = 进度达到 1000 完成落章次数（仅进度事件判定，Spec 事件只回读不重复累计）；saturatedCount = 浓度封顶次数；
 * successCount = 被接受并改了状态的事件。
 */
data class SealStampStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val completedCount: Int = 0,
    val saturatedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "completedCount" to completedCount,
        "saturatedCount" to saturatedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SealStampStats = SealStampStats()
    }
}
