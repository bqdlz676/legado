package io.legado.app.core.host.foldblank

/**
 * 空态统计只读快照（为什么这样做：累计计数与空态判定分离，Host 迁移不读统计；
 * 适用条件：壳层接线观测打点只消费 snapshot，不参与 Ready/Degraded 判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；空态总数 = 命中任一空态；
 * 分桶：无页面 / 折边过大 / 顶点越界；成功数 = 参数正常无空态；失败数 = 非法输入进 Failed。
 */
data class FoldblankStats(
    val eventTotal: Int = 0,
    val blankCount: Int = 0,
    val noPageCount: Int = 0,
    val oversizeCount: Int = 0,
    val oobCount: Int = 0,
    val successCount: Int = 0,
    val failedCount: Int = 0,
    val lastSeenMs: Long = 0L,
) {

    /** 只读计数快照：键名稳定，供后续接线观测打点；时间戳单列不混入整数计数表。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "blankCount" to blankCount,
        "noPageCount" to noPageCount,
        "oversizeCount" to oversizeCount,
        "oobCount" to oobCount,
        "successCount" to successCount,
        "failedCount" to failedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FoldblankStats = FoldblankStats()
    }
}
