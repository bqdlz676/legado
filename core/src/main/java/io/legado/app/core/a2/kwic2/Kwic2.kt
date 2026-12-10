package io.legado.app.core.a2.kwic2

/**
 * 上下文命中窗口内核：关键词前后各取 n 字、边界对齐与省略号插入位置、重叠加并。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局。
 * 切片按字符边界对齐，不在代理对（emoji / 生僻字扩展区）中间切开。
 */
object Kwic2 {

    /** 省略号文案；前段截断插在左侧，后段截断插在右侧。 */
    const val ELLIPSIS: String = "…"

    /**
     * 计算命中窗口半开区间。
     *
     * @param matchStart 命中起点（含）
     * @param matchEnd 命中终点（不含）
     * @param leftN 往前取字数；负值钳为 0 并标 [Mark2.CLAMPED]
     * @param rightN 往后取字数；负值钳为 0 并标 [Mark2.CLAMPED]
     */
    fun window(
        text: String,
        matchStart: Int,
        matchEnd: Int,
        leftN: Int,
        rightN: Int,
    ): KwicWindow2 {
        val len = text.length
        if (len == 0) return KwicWindow2(0, 0, Mark2.INVALID)
        if (matchStart < 0 || matchEnd > len || matchStart > matchEnd) {
            return KwicWindow2(0, 0, Mark2.INVALID)
        }
        var mark = Mark2.PLAIN
        val left = if (leftN < 0) {
            mark = Mark2.CLAMPED
            0
        } else leftN
        val right = if (rightN < 0) {
            mark = Mark2.CLAMPED
            0
        } else rightN

        val rawStart = matchStart - left
        val rawEnd = matchEnd + right
        val start = alignStart(text, rawStart.coerceIn(0, len))
        val end = alignEnd(text, rawEnd.coerceIn(0, len))

        val headTrimmed = matchStart > 0 && left > matchStart
        val tailTrimmed = matchEnd < len && right > len - matchEnd
        if (headTrimmed || tailTrimmed) {
            mark = worst(mark, Mark2.CLAMPED)
        }
        return KwicWindow2(start, end, mark)
    }

    /**
     * 切出命中片段回执：前段 / 命中段 / 后段原文 + 双侧截断留痕。
     * 省略号不写入原文段，由 [displayLeft] / [displayRight] 按边界位拼接。
     */
    fun render(
        text: String,
        matchStart: Int,
        matchEnd: Int,
        leftN: Int,
        rightN: Int,
    ): KwicHit2 {
        val len = text.length
        if (len == 0 || matchStart < 0 || matchEnd > len || matchStart > matchEnd) {
            return KwicHit2("", "", "", 0, 0, false, false, Mark2.INVALID)
        }
        val win = window(text, matchStart, matchEnd, leftN, rightN)
        val left = text.substring(win.start, matchStart)
        val match = text.substring(matchStart, matchEnd)
        val right = text.substring(matchEnd, win.end)
        val headTrim = matchStart > 0 && win.start == 0
        val tailTrim = matchEnd < len && win.end == len
        return KwicHit2(
            left = left,
            match = match,
            right = right,
            windowStart = win.start,
            windowEnd = win.end,
            headTrim = headTrim,
            tailTrim = tailTrim,
            mark = win.mark,
        )
    }

    /** 前段展示串：首侧截断时省略号插在左侧。 */
    fun displayLeft(hit: KwicHit2): String =
        if (hit.headTrim) ELLIPSIS + hit.left else hit.left

    /** 后段展示串：尾侧截断时省略号插在右侧。 */
    fun displayRight(hit: KwicHit2): String =
        if (hit.tailTrim) hit.right + ELLIPSIS else hit.right

    /**
     * 重叠加并：窗口按起点排序，重叠或端点相接合并为一段；INVALID 与零长段剔除。
     * 合并段标记取两侧最严口径（非法 > 钳制 > 推定 > 正常）。
     */
    fun mergeWindows(windows: List<KwicWindow2>): List<KwicWindow2> {
        val valid = windows.filter { it.mark != Mark2.INVALID && it.length > 0 }
        if (valid.isEmpty()) return emptyList()
        val sorted = valid.sortedBy { it.start }
        val out = ArrayList<KwicWindow2>()
        var cur = sorted[0]
        for (w in sorted.drop(1)) {
            if (w.start <= cur.end) {
                cur = KwicWindow2(
                    start = cur.start,
                    end = maxOf(cur.end, w.end),
                    mark = worst(cur.mark, w.mark),
                )
            } else {
                out.add(cur)
                cur = w
            }
        }
        out.add(cur)
        return out
    }

    /** 起点对齐字符边界：落在代理对低代理位时回退到对首。 */
    internal fun alignStart(text: String, index: Int): Int {
        if (index <= 0) return 0
        if (index >= text.length) return text.length
        if (index > 0 && text[index - 1].isHighSurrogate() && text[index].isLowSurrogate()) {
            return index - 1
        }
        return index
    }

    /** 终点对齐字符边界：终点前一位是高代理时回退一位，避免单切高代理。 */
    internal fun alignEnd(text: String, index: Int): Int {
        if (index <= 0) return 0
        if (index >= text.length) return text.length
        if (text[index - 1].isHighSurrogate()) return index - 1
        return index
    }

    /** 标记合并：非法 > 钳制 > 推定 > 正常。 */
    private fun worst(left: Mark2, right: Mark2): Mark2 {
        val rank = mapOf(
            Mark2.PLAIN to 0,
            Mark2.ASSUMED to 1,
            Mark2.CLAMPED to 2,
            Mark2.INVALID to 3,
        )
        return if ((rank[left] ?: 0) >= (rank[right] ?: 0)) left else right
    }
}
