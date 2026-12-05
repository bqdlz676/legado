package io.legado.app.core.host.relativitylab

/**
 * 实验台统计快照（只读累计，不参与状态判定）。
 *
 * 口径（本包子集）：
 * - eventTotal：Host 收到的每一条事件；
 * - rejectedCount：被拒绝的执行 / 跳过次数（未知步骤等）；
 * - blockedCount：前置未满足而被阻塞的执行次数；
 * - cycleCount：识别出依赖成环的次数；
 * - skippedCount：被跳过的步骤数；
 * - doneCount：完成的步骤数。
 */
data class RelativityLabStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val blockedCount: Int = 0,
    val cycleCount: Int = 0,
    val skippedCount: Int = 0,
    val doneCount: Int = 0,
) {

    /** 只读快照：键名稳定，不随实现漂移。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "blockedCount" to blockedCount,
        "cycleCount" to cycleCount,
        "skippedCount" to skippedCount,
        "doneCount" to doneCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RelativityLabStats = RelativityLabStats()
    }
}
