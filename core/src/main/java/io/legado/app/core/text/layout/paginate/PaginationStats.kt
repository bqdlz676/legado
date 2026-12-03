package io.legado.app.core.text.layout.paginate

/**
 * 分页统计：页数、超页高页数、平均每页行数、最满页余量。
 *
 * @property pageCount 总页数；空输入 0。
 * @property oversizePageCount 标 [PageBox.oversize] 的页数。
 * @property totalLines 输入总行数。
 * @property averageLinesPerPage 平均每页行数 = 总行数 / 页数；零页记 0.0，不除零。
 * @property fullestPageSlack 最满页余量（px）：各页「可用高 − 占用高」的最小值；
 *   超页高页余量为负；空输入记 0。
 */
data class PaginationStats(
    val pageCount: Int,
    val oversizePageCount: Int,
    val totalLines: Int,
    val averageLinesPerPage: Double,
    val fullestPageSlack: Int,
) {
    companion object {

        /** 空输入统计：全零，避免 0 被误读成「第 0 页有内容」。 */
        val Empty: PaginationStats = PaginationStats(0, 0, 0, 0.0, 0)

        /** 从分页结果单趟汇总；不复制行列，只累加计数器与余量。 */
        fun of(result: PaginationResult): PaginationStats {
            val pages = result.pages
            if (pages.isEmpty()) return Empty

            val usable = result.input.usableHeight
            var oversize = 0
            var slack = Int.MAX_VALUE
            for (box in pages) {
                if (box.oversize) oversize += 1
                val pageSlack = usable - box.occupiedHeight
                if (pageSlack < slack) slack = pageSlack
            }
            val average = result.lineCount.toDouble() / pages.size
            return PaginationStats(
                pageCount = pages.size,
                oversizePageCount = oversize,
                totalLines = result.lineCount,
                averageLinesPerPage = average,
                fullestPageSlack = slack,
            )
        }
    }
}
