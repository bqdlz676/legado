package io.legado.app.core.host.slatorder

/**
 * 简序统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒收数本包恒为 0；
 * 非法数 = 负时刻 / 越界标记索引次数；钳制数本包恒为 0；顺延数本包恒为 0；
 * 占位数 = 空序列批次；完成数 = 载入出就绪面孔的批次；疑点数 = 被标记乱序的批次。
 */
data class SlatorderStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val deferredCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
    val flaggedCount: Int = 0,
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
        "flaggedCount" to flaggedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SlatorderStats = SlatorderStats()
    }
}
