package io.legado.app.core.host.sealpulse

/**
 * 印章脉冲统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 非 IDLE 重复按下 / 无按压抬起 / Failed 挡回；
 * 非法数 = 阶段名解析失败；钳制数 = 尺寸 / 浓度越界被钳回；
 * 饱和数 = 压力超 1 浓度封顶；盖印数 = 抬起完成一次落印；
 * 成功数 = 被接受并改了状态的事件。
 */
data class SealPulseStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val saturatedCount: Int = 0,
    val stampedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "saturatedCount" to saturatedCount,
        "stampedCount" to stampedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SealPulseStats = SealPulseStats()
    }
}
