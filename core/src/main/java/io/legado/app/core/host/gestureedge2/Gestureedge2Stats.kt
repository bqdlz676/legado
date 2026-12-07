package io.legado.app.core.host.gestureedge2

/**
 * 边缘手势判定统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条 Observe；非法数 = 画布非正 / 坐标越界 / 阈值为负；
 * 钳制数 = 起点在画布内但未达边缘阈值的近距错过次数；完成数 = 命中边缘的次数；
 * 顺延数、占位数本包恒为 0，保留字段位以对齐四包统计契约。
 */
data class Gestureedge2Stats(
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
        val Empty: Gestureedge2Stats = Gestureedge2Stats()
    }
}
