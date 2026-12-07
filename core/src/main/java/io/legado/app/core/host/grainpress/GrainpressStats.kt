package io.legado.app.core.host.grainpress

/**
 * 压深装配统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒收数 = 透背或逼近透背次数；
 * 非法数 = 负时刻 / 压力越界 / 纸厚非正次数；钳制数 = 落入降级面孔次数；
 * 顺延数本包恒为 0；占位数 = 零压空态次数；完成数 = 装配出就绪压深面孔的次数。
 */
data class GrainpressStats(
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
        val Empty: GrainpressStats = GrainpressStats()
    }
}
