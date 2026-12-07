package io.legado.app.core.host.shelfregion

/**
 * 书架区域命中统计快照（只读累计，不参与状态判定）。
 *
 * 口径：tapTotal = 点击事件总数；hitCount = 命中书位次数；missCount = 未命中次数；
 * outOfBoundsCount = 越界未命中次数；invalidCount = 网格几何非法次数。
 * 空序列记 Empty，不除零。
 */
data class ShelfregionStats(
    val tapTotal: Int = 0,
    val hitCount: Int = 0,
    val missCount: Int = 0,
    val outOfBoundsCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "tapTotal" to tapTotal,
        "hitCount" to hitCount,
        "missCount" to missCount,
        "outOfBoundsCount" to outOfBoundsCount,
        "invalidCount" to invalidCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShelfregionStats = ShelfregionStats()
    }
}
