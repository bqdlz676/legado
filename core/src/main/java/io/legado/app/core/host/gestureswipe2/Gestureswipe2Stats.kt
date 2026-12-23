package io.legado.app.core.host.gestureswipe2

/**
 * 翻页滑动判定统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条 Track；非法数 = 时长非正或阈值为负；
 * 钳制数 = 样本有效但位移 / 速度未达阈值的次数；完成数 = 构成有效翻页的次数；
 * 顺延数、占位数本包恒为 0，保留字段位以对齐四包统计契约。
 */
data class Gestureswipe2Stats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val deferredCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "deferredCount" to deferredCount,
        "placeholderCount" to placeholderCount,
        "finishedCount" to finishedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: Gestureswipe2Stats = Gestureswipe2Stats()
    }
}
