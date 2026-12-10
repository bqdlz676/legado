package io.legado.app.core.bookendsheet.appendix

object AppendixCapacity {

    // 空正文至少占 1 页：附页条目出现在目录里就应有一页落点。
    private const val MIN_PAGES = 1

    private val LINE_SPLIT_REGEX = Regex("\r\n?|\n")

    /**
     * 估算正文占用页数：按行数除以每页容量向上取整，结果至少 1。
     * pageCapacity <= 0 按 1 兜底，与 planner 的容量规则一致。
     */
    fun pagesFor(body: String, pageCapacity: Int): Int {
        val capacity = if (pageCapacity <= 0) 1 else pageCapacity
        val lines = if (body.isBlank()) 1 else LINE_SPLIT_REGEX.split(body).size
        val pages = (lines + capacity - 1) / capacity // 向上取整，纯整数运算避免浮点误差
        return maxOf(MIN_PAGES, pages)
    }
}
