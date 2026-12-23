package io.legado.app.core.paginate.flow

import io.legado.app.core.paginate.pager.PageSlice

/**
 * 字号 / 行距变化后的阅读位置重规划器。
 *
 * 为什么按页首行折算：字号缩放会改变每页可排行数，旧页号在新页表里不再指向同一段文字。
 * 若直接按「旧页号 / 旧页数」比例映射，阅读位置会漂到章节中部；最稳的线索是当前页的
 * 首行全局行号——它是用户上一轮阅读的起点，用新容量把该行号折成新页号，翻页后视线仍
 * 落在原先那一段。越界（新表为空、行号超出末行）一律夹取到合法边界，不返回负页号。
 */
object RebuildPlanner {

    /**
     * 重规划当前页号。
     *
     * @param oldPages 旧页表（字号变化前）
     * @param newLinesPerPage 新每页行数；≤0 兜底为 1
     * @param currentPage 旧表当前页号；越界先夹到旧表合法范围
     * @return 新表页号；旧表为空返回 0，其余情况夹在 `[0, 末页]`
     */
    fun replan(
        oldPages: List<PageSlice>,
        newLinesPerPage: Int,
        currentPage: Int,
    ): Int {
        if (oldPages.isEmpty()) return 0

        val capacity = if (newLinesPerPage <= 0) 1 else newLinesPerPage
        val safeCurrent = currentPage.coerceIn(0, oldPages.lastIndex)
        val anchorLine = oldPages[safeCurrent].startLine

        val totalLines = oldPages.last().endLine
        val newPage = anchorLine / capacity
        val lastNewPage = if (totalLines <= 0) 0 else (totalLines - 1) / capacity
        return newPage.coerceIn(0, lastNewPage)
    }
}
