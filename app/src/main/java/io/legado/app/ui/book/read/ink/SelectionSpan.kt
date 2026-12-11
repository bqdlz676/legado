package io.legado.app.ui.book.read.ink

/**
 * 跨页选字的区间切分（长计划 N-054）——纯算术，不碰 View / 引擎。
 *
 * 为什么必须切分：选字可以横跨三页，但高亮只能一笔一笔画在当前页的坐标系里；
 * 直接把「选中区间」交给渲染层，渲染层要么只画首字所在页（第二页起没有高亮，用户以为没选中），
 * 要么把偏移当本页偏移去画（高亮落到别人家的字上）。
 *
 * 三条口径与各自的反例：
 *  1. 反向拖动（end < start）自动交换，而不是返回空——手指从右往左拖是最常见的动作；
 *  2. 与页区间取交集后按页序输出，页序升序——高亮按页绘制，乱序会让覆写顺序错；
 *  3. 越界夹到全章字符流 `0..totalChars-1`，空区间返回空表而不是「一整页全选中」。
 */
object SelectionSpan {

    /** 一段落在某页上的高亮区间；[startOffset]/[endOffset] 均为半开区间 [start, end)。 */
    data class PageSegment(val pageIndex: Int, val startOffset: Int, val endOffset: Int) {
        val charCount: Int get() = endOffset - startOffset
    }

    /**
     * @param startOffset 选中起点（含）
     * @param endOffset 选中终点（不含）
     * @param pageRanges 每页的字符区间（互逆于引擎 `offsetRangeOfPage`，按页序升序）
     * @param totalChars 全章字符总数，用于夹取越界
     */
    fun split(
        startOffset: Int,
        endOffset: Int,
        pageRanges: List<IntRange>,
        totalChars: Int,
    ): List<PageSegment> {
        if (pageRanges.isEmpty() || totalChars <= 0) return emptyList()
        val lo = minOf(startOffset, endOffset).coerceIn(0, totalChars)
        val hi = maxOf(startOffset, endOffset).coerceIn(0, totalChars)
        if (hi <= lo) return emptyList()
        val out = ArrayList<PageSegment>(3)
        pageRanges.forEachIndexed { pageIndex, range ->
            if (range.isEmpty()) return@forEachIndexed
            val segStart = maxOf(lo, range.first)
            // IntRange 是闭区间，转半开时要 +1；同时夹到 hi 与页尾之后一位。
            val segEnd = minOf(hi, range.last + 1)
            if (segEnd > segStart) {
                out.add(PageSegment(pageIndex, segStart, segEnd))
            }
        }
        return out
    }

    /**
     * 选区是否「有效」：至少一个字符，且两端的**字序**与拖动方向无关。
     * 长按未移动时 start == end，属无效选区（此时应显示光标而不是高亮）。
     */
    fun isValid(startOffset: Int, endOffset: Int): Boolean = startOffset != endOffset

    /** 选区覆盖的字符数（跨页求和，用于「已选 12 字」这类反馈）。 */
    fun totalChars(segments: List<PageSegment>): Int = segments.sumOf { it.charCount }
}
