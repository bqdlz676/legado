package io.legado.app.core.host.gestureblank

/**
 * 手势空态判定统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条 Inspect；拒收数 = 坐标缺失；
 * 非法数 = 阈值为负；钳制数 = 画布尺寸为零；完成数 = 上下文齐备走正常路径；
 * 顺延数、占位数本包恒为 0，保留字段位以对齐四包统计契约。
 */
data class GestureblankStats(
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
        val Empty: GestureblankStats = GestureblankStats()
    }
}
