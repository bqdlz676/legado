package io.legado.app.core.host.slatbind

/**
 * 束绳几何统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒收数本包恒为 0（空态不视为拒收）；
 * 非法数 = 负时刻 / 负数量 / 零宽零高 / 绳数非正的批次；钳制数 = 简宽或简高越界被钳回；
 * 顺延数本包恒为 0；占位数 = 简数为零的空态批次；完成数 = 装配出就绪面孔的批次。
 */
data class SlatbindStats(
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
        val Empty: SlatbindStats = SlatbindStats()
    }
}
