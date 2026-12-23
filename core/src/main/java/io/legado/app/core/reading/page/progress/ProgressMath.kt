package io.legado.app.core.reading.page.progress

/**
 * 分页进度纯计算：百分比、剩余页、页号反查；除零保护在入口先做。
 *
 * 〔口径对齐 text/layout/progress/ProgressPoint.ratioOf〕
 * - total ≤ 0：空拓扑，百分比 0，页号反查 0。
 * - total == 1：单页即末页，百分比 100%。
 * - 其余：current 先夹 `[0, total-1]`，比值 `current / (total - 1)`。
 * - 剩余页 = `max(0, total - 1 - current)`，不返负数。
 */
object ProgressMath {

    /** 当前页页内百分比 0..100；除零 / 单页口径如上。 */
    fun percent(currentPage: Int, totalPages: Int): Int {
        if (totalPages <= 0) return 0
        if (totalPages == 1) return 100
        val current = currentPage.coerceIn(0, totalPages - 1)
        return Math.round(current.toDouble() / (totalPages - 1) * 100).toInt()
    }

    /** 剩余未读页；当前页超前 / 贴尾均记 0。 */
    fun remaining(currentPage: Int, totalPages: Int): Int =
        (totalPages - 1 - currentPage).coerceAtLeast(0)

    /** 百分比 0..100 反查页号；结果夹 `[0, total-1]`，空拓扑返 0。 */
    fun pageForPercent(percent: Int, totalPages: Int): Int {
        if (totalPages <= 0) return 0
        if (totalPages == 1) return 0
        val p = percent.coerceIn(0, 100)
        val page = p * (totalPages - 1) / 100
        return page.coerceIn(0, totalPages - 1)
    }
}
