package io.legado.app.core.host.ribbonstack

/**
 * 书签叠放统计只读快照（为什么这样做：累计计数与层叠判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；追加数 = 被接受进列表的书签；移除数 = 成功移除的条目；
 * 拒数 = Failed / Empty 下被挡回的动作；钳制数 = 书签位置越界被钳回；
 * 幂等数 = 空列表再次清空未改状态；非法数 = 页高非正登记；最近时间戳 = 最后一次注入的 nowMs。
 */
data class RibbonstackStats(
    val eventTotal: Int = 0,
    val addedCount: Int = 0,
    val removedCount: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val idempotentCount: Int = 0,
    val invalidCount: Int = 0,
    val successCount: Int = 0,
    val lastStamp: Long = 0L,
) {

    /** 只读快照：键名稳定，计数与时间戳一并对外，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "eventTotal" to eventTotal.toLong(),
        "addedCount" to addedCount.toLong(),
        "removedCount" to removedCount.toLong(),
        "rejectedCount" to rejectedCount.toLong(),
        "clampedCount" to clampedCount.toLong(),
        "idempotentCount" to idempotentCount.toLong(),
        "invalidCount" to invalidCount.toLong(),
        "successCount" to successCount.toLong(),
        "lastStamp" to lastStamp,
    )

    companion object {
        /** 空统计：全零，时间戳为 0，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RibbonstackStats = RibbonstackStats()
    }
}
