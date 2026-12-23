package io.legado.app.core.host.typeblank2

/**
 * 排版空态统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 非空态次数 = 参数全部合法的评估次数；
 * - 字号越界次数 = 字号低于 9 或高于 64 的评估次数；
 * - 行距非法次数 = 倍率低于 800 或高于 2000 的评估次数；
 * - 视口过小次数 = 视口高低于 24 的评估次数；
 * - 非法入参次数 = 任一参数为负的评估次数；
 * - 复位次数 = Reset 事件累计。
 */
data class Typeblank2Stats(
    val eventTotal: Int = 0,
    val noneCount: Int = 0,
    val fontCount: Int = 0,
    val ratioCount: Int = 0,
    val viewportCount: Int = 0,
    val invalidCount: Int = 0,
    val resetCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "noneCount" to noneCount,
        "fontCount" to fontCount,
        "ratioCount" to ratioCount,
        "viewportCount" to viewportCount,
        "invalidCount" to invalidCount,
        "resetCount" to resetCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: Typeblank2Stats = Typeblank2Stats()
    }
}
