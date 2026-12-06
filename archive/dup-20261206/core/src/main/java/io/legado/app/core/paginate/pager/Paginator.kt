package io.legado.app.core.paginate.pager

/**
 * 行流分页器：把全局行号区间按固定每页行数切成 [PageSlice] 表。
 *
 * 〔规则〕
 * - 每页容量 ≤ 0 属脏配置，按 1 行兜底，不允许出现 0 行 / 负行容量；
 * - 末页可不满（余量不足一页），不补空行；
 * - [totalLines] ≤ 0 返回空表，不造空页；
 * - [pageOfLine] 把全局行号折算成页号：负数归第 0 页，超出末行夹到最后一页，不越界。
 *
 * 〔纯度〕纯规则：不读 IO / 时钟 / 随机，不就地改动入参；容量在构造时定档，分页结果
 * 确定性可复现。章界是否另起页由上层流层决定，本器只按行号切片。
 */
class Paginator(linesPerPage: Int) {

    /** 每页行数；构造时定档，≤0 兜底为 1。 */
    private val capacity: Int = if (linesPerPage <= 0) 1 else linesPerPage

    /** 最近一次分页的总行数；供 [pageOfLine] 夹取末页边界，未分页时为 0。 */
    private var lastTotalLines: Int = 0

    /**
     * 按容量切页。
     *
     * @param totalLines 全局行流总行数；≤0 返回空表
     * @return 页表，页序号 0 起始，末页行数 ≤ 容量
     */
    fun paginate(totalLines: Int): List<PageSlice> {
        lastTotalLines = totalLines.coerceAtLeast(0)
        if (lastTotalLines == 0) {
            return emptyList()
        }
        val pageCount = (lastTotalLines + capacity - 1) / capacity
        return List(pageCount) { i ->
            val start = i * capacity
            val end = minOf(start + capacity, lastTotalLines)
            PageSlice(index = i, startLine = start, endLine = end)
        }
    }

    /**
     * 全局行号 → 页号。
     *
     * 负数归第 0 页；行号超出末行夹到最后一页；从未分页（行流为空）时返回 0。
     */
    fun pageOfLine(line: Int): Int {
        if (line < 0) return 0
        if (lastTotalLines <= 0) return 0
        val rawPage = line / capacity
        val lastPage = (lastTotalLines - 1) / capacity
        return rawPage.coerceIn(0, lastPage)
    }
}
