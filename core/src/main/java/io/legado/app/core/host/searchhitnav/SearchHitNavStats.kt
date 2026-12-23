package io.legado.app.core.host.searchhitnav

/**
 * 命中跳转统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 零命中时步进被拒；非法数 = JumpTo 越界；
 * 钳制数保留字段位对齐三包契约；回绕数 = 头尾越过边界回绕的次数；成功数 = 被接受的步进 / 跳转。
 */
data class SearchHitNavStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val wrappedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "wrappedCount" to wrappedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SearchHitNavStats = SearchHitNavStats()
    }
}
