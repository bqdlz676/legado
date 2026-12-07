package io.legado.app.core.host.fontpreview

/**
 * 预览装配统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒收数 = 版面非正 / 行高为零等被拒收次数；
 * 非法数 = 字号 / 倍数越界次数；降级数 = 落入 Degraded 次数；兜底数 = 越界回落默认次数；
 * 装配数 = 成功完成一次装配次数；空文本数 = 示例文本为空次数；截断数 = 容量不足截断次数。
 */
data class FontpreviewStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val degradedCount: Int = 0,
    val fallbackCount: Int = 0,
    val assembleCount: Int = 0,
    val emptyTextCount: Int = 0,
    val truncatedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "degradedCount" to degradedCount,
        "fallbackCount" to fallbackCount,
        "assembleCount" to assembleCount,
        "emptyTextCount" to emptyTextCount,
        "truncatedCount" to truncatedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FontpreviewStats = FontpreviewStats()
    }
}
