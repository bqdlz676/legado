package io.legado.app.core.host.bookcardgrid

/**
 * 书架网格统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 宽度非法等被拒收次数；
 * 非法数本包语义恒为 0，保留字段位；钳制数 = 进度越界被钳制次数；
 * 推导数 = 列数 / 行数重算次数；兜底数 = 标题或作者走兜底文案的条目次数；
 * 双击数本包恒为 0，保留字段位对齐三包统计契约。
 */
data class BookCardGridStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val doubledCount: Int = 0,
    val fallbackCount: Int = 0,
    val derivedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "doubledCount" to doubledCount,
        "fallbackCount" to fallbackCount,
        "derivedCount" to derivedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BookCardGridStats = BookCardGridStats()
    }
}
