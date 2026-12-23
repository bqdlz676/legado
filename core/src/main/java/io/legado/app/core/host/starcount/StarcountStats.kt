package io.legado.app.core.host.starcount

/**
 * 排布统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 钳制数 = 版心宽 / 星径 / 行数越软区间；幂等数 = 连续相同原始输入；成功数 = 被接受
 * 并改了状态的事件；槽位总数 = 历次生成的行数条数；星标总数 = 历次累计星数。
 */
data class StarcountStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
    val slotTotal: Int = 0,
    val starTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
        "slotTotal" to slotTotal,
        "starTotal" to starTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: StarcountStats = StarcountStats()
    }
}
