package io.legado.app.core.host.shelfprogressring

/**
 * 进度环统计只读快照（累计计数，不参与状态判定）；data class 由编译器生成
 * copy/equals/hashCode/toString，本件不手写任何等价关系方法。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 总页数 ≤0 被挡回；钳制数 = 已读页越界；
 * 吸附数 = 弧长吸附到最近十二分位；重算数 = 总量变化后已读页按比例重算；
 * 成功数 = 被接受并改了快照的事件。本包无丢弃 / 非法支路，对应字段不设。
 */
data class ShelfprogressringStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val snappedCount: Int = 0,
    val remappedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "snappedCount" to snappedCount,
        "remappedCount" to remappedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShelfprogressringStats = ShelfprogressringStats()
    }
}
