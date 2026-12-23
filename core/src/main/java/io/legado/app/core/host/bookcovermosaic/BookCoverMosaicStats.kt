package io.legado.app.core.host.bookcovermosaic

/**
 * 封面马赛克统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 被规则拦下不改快照的事件（本包当前恒 0，契约对齐留位）；
 * 非法数 = 非法列数回落 3 与非正权重归一 1.0 的合计次数；钳制数 = 间距越界被夹到 [0, 16] 的次数；
 * 占位数 = 缺封面以占位块保留的格子数；成功数 = 被接受并落定的批次 / 配置更新。
 */
data class BookCoverMosaicStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val placeholderCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "placeholderCount" to placeholderCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BookCoverMosaicStats = BookCoverMosaicStats()
    }
}
