package io.legado.app.core.host.inkwell2

/**
 * 墨池边界统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 钳制数 = 画布尺寸或安全边距越软区间；幂等数 = 连续相同原始输入；成功数 = 被接受并
 * 改了状态的事件；回收数 / 留存数 = 投放粒子的两种去向。
 */
data class Inkwell2Stats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
    val recycledCount: Int = 0,
    val retainedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
        "recycledCount" to recycledCount,
        "retainedCount" to retainedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: Inkwell2Stats = Inkwell2Stats()
    }
}
