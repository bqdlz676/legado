package io.legado.app.core.host.fontrule

/**
 * 行距规则统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒收数 = 负值等被拒收次数；
 * 非法数 = 字号 / 倍数越界次数；降级数 = 落入 Degraded 的次数；
 * 兜底数 = 越界后回落默认字号与推荐倍数次数；推荐数 = 走 Recommend 路径次数；
 * 倍数越界数 = 倍数超出合法区间次数；字号越界数 = 字号超出合法区间次数。
 */
data class FontruleStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val degradedCount: Int = 0,
    val fallbackCount: Int = 0,
    val recommendCount: Int = 0,
    val ratioOutCount: Int = 0,
    val sizeOutCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "degradedCount" to degradedCount,
        "fallbackCount" to fallbackCount,
        "recommendCount" to recommendCount,
        "ratioOutCount" to ratioOutCount,
        "sizeOutCount" to sizeOutCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FontruleStats = FontruleStats()
    }
}
