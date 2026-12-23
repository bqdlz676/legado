package io.legado.app.core.host.lampglow

/**
 * 烛光晕统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = Failed 挡回；
 * 钳制数 = 环境亮度越界被钳回；量化数 = 色温向下取整到 100 的倍数；
 * 回落数 = 非夜间模式回落 6500 与满呼吸；幂等数 = 连续相同环境亮度；
 * 成功数 = 被接受并改了状态的事件。
 */
data class LampglowStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val quantizedCount: Int = 0,
    val resetCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "quantizedCount" to quantizedCount,
        "resetCount" to resetCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LampglowStats = LampglowStats()
    }
}
