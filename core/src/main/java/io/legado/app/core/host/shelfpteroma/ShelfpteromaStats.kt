package io.legado.app.core.host.shelfpteroma

/**
 * 翼墙统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 成功数 = 被接受并改了状态的事件；
 * - 拒数 = Failed 态下被拦的常规事件、非法取值事件；
 * - 钳制数 = 段数或内缩量越界被截断的次数（判据①②）；
 * - 鼓凸数 = 内缩量低于阈值、判为鼓凸的次数（判据④）；
 * - 幂等数 = 与既有段数+内缩量完全相同的重复设定次数（判据⑤）。
 */
data class PteromaStats(
    val eventTotal: Int = 0,
    val successCount: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val bulgingCount: Int = 0,
    val idempotentCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "successCount" to successCount,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "bulgingCount" to bulgingCount,
        "idempotentCount" to idempotentCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无设定」。 */
        val Empty: PteromaStats = PteromaStats()
    }
}
