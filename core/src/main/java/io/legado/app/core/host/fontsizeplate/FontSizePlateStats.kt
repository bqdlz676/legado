package io.legado.app.core.host.fontsizeplate

/**
 * 字号面板统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 钳后无变化 / 被拒收次数；
 * 非法数 = 越界预设下标次数；钳制数 = 字号或行距越界被钳制次数；
 * 预设数 = 命中合法预设次数；提交数 = Commit 次数；
 * 双击数、兜底数本包恒为 0，保留字段位对齐三包统计契约。
 */
data class FontSizePlateStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val doubledCount: Int = 0,
    val fallbackCount: Int = 0,
    val presetCount: Int = 0,
    val commitCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "doubledCount" to doubledCount,
        "fallbackCount" to fallbackCount,
        "presetCount" to presetCount,
        "commitCount" to commitCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FontSizePlateStats = FontSizePlateStats()
    }
}
