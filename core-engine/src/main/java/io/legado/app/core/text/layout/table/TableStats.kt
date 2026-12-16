package io.legado.app.core.text.layout.table

/**
 * 表格分页统计：页数、超页高行数、折行行数、超宽列名列表。
 *
 * @property pageCount 总页数；空表为 0。
 * @property oversizeRowCount 标 [RowBox.oversize] 的行数（超页高独占行）。
 * @property wrappedRowCount 标 [RowBox.wrapped] 的行数（任一格折行即计入）。
 * @property overflowCols 超宽列名列表，序与列序一致；内容超宽需换行、不裁字。
 * @property totalRows 落位总行数（表头 + 正文 + 合计），供自洽校验。
 */
data class TableStats(
    val pageCount: Int,
    val oversizeRowCount: Int,
    val wrappedRowCount: Int,
    val overflowCols: List<String>,
    val totalRows: Int,
) {

    companion object {
        /** 空表统计：全零、空列名，避免 0 被误读成「第 0 页有内容」。 */
        val Empty: TableStats = TableStats(0, 0, 0, emptyList(), 0)

        /** 从分页结果单趟汇总；不复制行内容，只累加计数器与列名。 */
        fun of(result: TablePagerResult): TableStats {
            val pages = result.pages
            if (pages.isEmpty()) return Empty

            var oversize = 0
            var wrapped = 0
            var total = 0
            for (page in pages) {
                for (row in page.header + page.rows) {
                    total += 1
                    if (row.oversize) oversize += 1
                    if (row.wrapped) wrapped += 1
                }
            }
            return TableStats(
                pageCount = pages.size,
                oversizeRowCount = oversize,
                wrappedRowCount = wrapped,
                overflowCols = result.columnWidths.overflowCols,
                totalRows = total,
            )
        }
    }
}
