package io.legado.app.core.host.fontsize

/**
 * 字号档位统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒收数 = 屏宽非正数等被拒收次数；
 * 非法数 = 字号 / 屏宽越界次数；钳位数 = 字号被上下界收拢次数；
 * 兜底数 = 组合不合法回落到默认档次数；步进上 / 下次数；过窄数 = 屏宽低于最小宽度次数。
 */
data class FontsizeStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val fallbackCount: Int = 0,
    val stepUpCount: Int = 0,
    val stepDownCount: Int = 0,
    val narrowCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "fallbackCount" to fallbackCount,
        "stepUpCount" to stepUpCount,
        "stepDownCount" to stepDownCount,
        "narrowCount" to narrowCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FontsizeStats = FontsizeStats()
    }
}
