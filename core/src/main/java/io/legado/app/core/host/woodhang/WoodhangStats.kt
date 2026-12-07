package io.legado.app.core.host.woodhang

/**
 * 挂孔对位统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒收数 = 偏孔降级次数；
 * 非法数 = 负时刻 / 牌高非正 / 孔位越界次数；钳制数 = 落入降级面孔次数；
 * 顺延数本包恒为 0；占位数 = 未挂牌空态次数；完成数 = 装配出居中挂孔面孔的次数。
 */
data class WoodhangStats(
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
        val Empty: WoodhangStats = WoodhangStats()
    }
}
