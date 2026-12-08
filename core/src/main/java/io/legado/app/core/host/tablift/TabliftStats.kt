package io.legado.app.core.host.tablift

/**
 * 按压抬起统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；按压数 = 被接受的 Press；切换数 = 越过阈 500 的次数；
 * 饱和数 = 进度顶到 1000 的次数；抬起数 = Release 回弹次数；拒绝数 = 空态 / Failed 下被挡回；
 * 非法数 = 进度越界。
 */
data class TabliftStats(
    val eventTotal: Int = 0,
    val pressCount: Int = 0,
    val toggleCount: Int = 0,
    val saturatedCount: Int = 0,
    val releaseCount: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "pressCount" to pressCount,
        "toggleCount" to toggleCount,
        "saturatedCount" to saturatedCount,
        "releaseCount" to releaseCount,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TabliftStats = TabliftStats()
    }
}
