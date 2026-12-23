package io.legado.app.core.host.folioblank

/**
 * 空态分流统计只读快照（为什么这样做：各空态计数与分流判定分离，Host 迁移不读统计；
 * 适用条件：壳层接线观测打点只消费 snapshot，不参与 Ready/Empty 判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = Failed 下被挡回；成功数 = 规格有效；
 * 全张零 / 折数零 / 版心非法三类空态各自计数；失败数 = 非法输入进 Failed。
 */
data class BlankStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val failedCount: Int = 0,
    val successCount: Int = 0,
    val fullZeroCount: Int = 0,
    val foldsZeroCount: Int = 0,
    val bodyIllegalCount: Int = 0,
    val lastSeenMs: Long = 0L,
) {

    /** 只读计数快照：键名稳定，供后续接线观测打点；时间戳单列不混入整数计数表。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "failedCount" to failedCount,
        "successCount" to successCount,
        "fullZeroCount" to fullZeroCount,
        "foldsZeroCount" to foldsZeroCount,
        "bodyIllegalCount" to bodyIllegalCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BlankStats = BlankStats()
    }
}
