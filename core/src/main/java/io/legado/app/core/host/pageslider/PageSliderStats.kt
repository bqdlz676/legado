package io.legado.app.core.host.pageslider

/**
 * 页码滑条统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 边界步进 / 拖拽中步进 / 无方向步进；
 * 非法数 = 区间非法回落 0..1 或步长 ≤0 回落 1；钳制数 = Seek 越出 [min, max] 被钳；
 * 对齐数 = 钳制后取值与步长倍数不一致被向下对齐。本包无丢弃支路，故不设 dropped 字段。
 */
data class PageSliderStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val snappedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "snappedCount" to snappedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PageSliderStats = PageSliderStats()
    }
}
