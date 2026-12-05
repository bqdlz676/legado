package io.legado.app.core.host.pagethumb

/**
 * 页脊缩略统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 无书状态下被挡回的 MoveTo；
 * 丢弃数 = 标记页越界被丢弃；非法数 = kind 非 BOOKMARK / NOTE 回落 BOOKMARK；
 * 去重数 = 同页重复标记只留先到者；钳制数 = 当前页越界钳到 [1,total]；
 * 成功数 = 被接受并改了状态的事件。本包无批注切换 / 幂等支路，对应字段不设。
 */
data class PagethumbStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val droppedCount: Int = 0,
    val invalidCount: Int = 0,
    val dedupedCount: Int = 0,
    val clampedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "droppedCount" to droppedCount,
        "invalidCount" to invalidCount,
        "dedupedCount" to dedupedCount,
        "clampedCount" to clampedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PagethumbStats = PagethumbStats()
    }
}
