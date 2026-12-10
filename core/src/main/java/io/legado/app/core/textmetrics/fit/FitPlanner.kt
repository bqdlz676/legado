package io.legado.app.core.textmetrics.fit

import io.legado.app.core.textmetrics.count.CharacterCounter

/**
 * 排版装填规划：先切出第一页，再按余量估算后续页数，尾部原文整体保留为 overflow。
 */
object FitPlanner {

    /**
     * 生成装填方案。
     * @param charsPerLine 每行字符数；<=0 兜底为 1。
     * @param linesPerPage 每页行数；<=0 兜底为 1。
     * @return FitPlan：pages 为装下全文所需总页数，overflow 为第一页之后的剩余原文，绝不丢字。
     */
    fun plan(text: String, charsPerLine: Int, linesPerPage: Int): FitPlan {
        val width = if (charsPerLine <= 0) 1 else charsPerLine
        val lines = if (linesPerPage <= 0) 1 else linesPerPage
        if (text.isEmpty()) return FitPlan(linesPerPage = lines, pages = 0, overflow = "")

        val (_, remainder) = PageTrimmer.trim(text, width, lines)
        val remainChars = CharacterCounter.visible(remainder)
        val remainLines = LineEstimator.lines(remainChars, width, breakAtWidth = false)
        val remainPages = ceilDiv(remainLines, lines)
        val totalPages = 1 + remainPages // 第一页加上后续余量页；余量为 0 时总页数即 1
        return FitPlan(linesPerPage = lines, pages = totalPages, overflow = remainder)
    }

    // 向上取整除法：余量不足一页也计一页；a<=0 时无余量，回 0。
    private fun ceilDiv(a: Int, b: Int): Int = if (a <= 0) 0 else (a + b - 1) / b
}
