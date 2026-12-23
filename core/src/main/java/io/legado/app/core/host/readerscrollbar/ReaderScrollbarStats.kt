package io.legado.app.core.host.readerscrollbar

/**
 * 滚动条统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的全部事件；拒数 = 拖动中滚动 / 未测量拖动等被驳回；
 * 钳制数 = 偏移越过 [0, content - viewport] 被限位；防护数 = 内容高度为 0 触发除零防护；
 * 隐藏数 = 内容不高于视口滑块隐藏。空序列记 [Empty]，不除零。
 */
data class ReaderScrollbarStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val guardCount: Int = 0,
    val hiddenCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "guardCount" to guardCount,
        "hiddenCount" to hiddenCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReaderScrollbarStats = ReaderScrollbarStats()
    }
}
