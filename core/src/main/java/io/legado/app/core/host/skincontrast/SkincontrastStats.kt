package io.legado.app.core.host.skincontrast

/**
 * 皮肤可读性统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready / Degraded 判定）。
 *
 * 口径（对齐四包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 打包色值非法或门槛 NaN 被挡回；
 * 门槛钳制数 = 对比比门槛越界被钳回 [1, 21]；通过数 / 未达标数 = 评估收口后的方向分流；
 * 成功数 = 被接受并改了状态的评估。本包无去重 / 填充支路，对应字段不设。
 */
data class SkincontrastStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val thresholdClampedCount: Int = 0,
    val passCount: Int = 0,
    val failCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "thresholdClampedCount" to thresholdClampedCount,
        "passCount" to passCount,
        "failCount" to failCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SkincontrastStats = SkincontrastStats()
    }
}
