package io.legado.app.core.host.authorpage

/**
 * 作者主页统计快照（只读累计，不参与状态判定）。
 *
 * 口径（本包子集）：
 * - eventTotal：Host 收到的每一条事件；
 * - rejectedCount：被拒绝的事件（无作者切换 / 重试资格无效等）；
 * - clampedCount：越界钳制次数（本包预留，恒 0）；
 * - invalidCount：非法关注态回落 NONE 的条数；
 * - reconciledCount：bookCount 与 books.size 对账归一的条数；
 * - toggledCount：关注态有效切换次数；
 * - fallbackCount：简介为空落入占位的条数。
 *
 * 同批另外两包（bookdetailpane / reviewpanel）各自取自己的统计子集，键名稳定。
 */
data class AuthorPageStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val invalidCount: Int = 0,
    val reconciledCount: Int = 0,
    val toggledCount: Int = 0,
    val fallbackCount: Int = 0,
) {

    /** 只读快照：键名稳定，不随实现漂移。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "invalidCount" to invalidCount,
        "reconciledCount" to reconciledCount,
        "toggledCount" to toggledCount,
        "fallbackCount" to fallbackCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: AuthorPageStats = AuthorPageStats()
    }
}
