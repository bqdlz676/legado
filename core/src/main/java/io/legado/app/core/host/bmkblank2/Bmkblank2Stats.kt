package io.legado.app.core.host.bmkblank2

/**
 * 空态评估统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 非空态次数 = 内容可正常展示的评估次数；
 * - 无书签次数 = 书签计数为零的评估次数；
 * - 空文本次数 = 行数为零的评估次数；
 * - 全坏行次数 = 好行为零且坏行大于零的评估次数；
 * - 非法入参次数 = 任一计数为负的评估次数；
 * - 复位次数 = Reset 事件累计。
 */
data class Bmkblank2Stats(
    val eventTotal: Int = 0,
    val noneCount: Int = 0,
    val noBookmarkCount: Int = 0,
    val emptyTextCount: Int = 0,
    val allBadCount: Int = 0,
    val invalidCount: Int = 0,
    val resetCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "noneCount" to noneCount,
        "noBookmarkCount" to noBookmarkCount,
        "emptyTextCount" to emptyTextCount,
        "allBadCount" to allBadCount,
        "invalidCount" to invalidCount,
        "resetCount" to resetCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: Bmkblank2Stats = Bmkblank2Stats()
    }
}
