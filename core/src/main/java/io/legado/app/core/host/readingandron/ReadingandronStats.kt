package io.legado.app.core.host.readingandron

/**
 * 读厅统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；clampedCount = 任一维度越界被钳制的次数；
 * disturbCount = 落定为扰扰的次数；idempotentCount = 同参重复事件的次数；
 * settleCount = 成功落定（非幂等）的次数；invalidCount = 非法输入落 Failed 的次数（纯 Int 路径恒 0，预留口径）。
 */
data class ReadingandronStats(
    val eventTotal: Int = 0,
    val clampedCount: Int = 0,
    val disturbCount: Int = 0,
    val idempotentCount: Int = 0,
    val settleCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "clampedCount" to clampedCount,
        "disturbCount" to disturbCount,
        "idempotentCount" to idempotentCount,
        "settleCount" to settleCount,
        "invalidCount" to invalidCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingandronStats = ReadingandronStats()
    }
}
