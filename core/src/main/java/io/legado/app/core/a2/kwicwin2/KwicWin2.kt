package io.legado.app.core.a2.kwicwin2

/**
 * 词级上下文窗内核：命中附近左右窗语词抽取、窗长截断、词边界回退、重叠窗合并。
 *
 * 与既有 kwic2（字符级窗口）职责分离：本包只做词元级切片与合并，不做倒排索引；
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局。
 */
object KwicWin2 {

    /**
     * 以命中为中心取左右各 n 个词元。
     *
     * @param hitStart 命中起点（含）
     * @param hitEnd 命中终点（不含）
     * @param leftWords 左侧取词数；负值钳为 0 并记 [MarkW2.CLAMPED]
     * @param rightWords 右侧取词数；负值钳为 0 并记 [MarkW2.CLAMPED]
     */
    fun window(
        text: String,
        hitStart: Int,
        hitEnd: Int,
        leftWords: Int,
        rightWords: Int,
    ): WinWindow2 {
        val len = text.length
        if (len == 0 || hitStart < 0 || hitEnd > len || hitStart > hitEnd) {
            return WinWindow2(-1, null, emptyList(), emptyList(), 0, 0, hitStart, hitEnd, MarkW2.INVALID)
        }
        val tokens = Tokenizer2.splitWords(text)
        if (tokens.isEmpty()) {
            return WinWindow2(-1, null, emptyList(), emptyList(), 0, 0, hitStart, hitEnd, MarkW2.INVALID)
        }

        var mark = MarkW2.PLAIN
        val leftN = if (leftWords < 0) {
            mark = MarkW2.CLAMPED
            0
        } else {
            leftWords
        }
        val rightN = if (rightWords < 0) {
            mark = MarkW2.CLAMPED
            0
        } else {
            rightWords
        }

        val center = locateCenter(tokens, hitStart)
            ?: return WinWindow2(-1, null, emptyList(), emptyList(), 0, 0, hitStart, hitEnd, MarkW2.INVALID)
        if (center.assumed) mark = worst(mark, MarkW2.ASSUMED)
        val c = center.index

        val leftLo = maxOf(0, c - leftN)
        val rightHi = minOf(tokens.size, c + 1 + rightN)
        val left = tokens.subList(leftLo, c)
        val right = tokens.subList(c + 1, rightHi)

        val headCut = leftLo > 0
        val tailCut = c + 1 + rightN < tokens.size
        if (headCut || tailCut) mark = worst(mark, MarkW2.CLAMPED)

        val start = (left.firstOrNull() ?: tokens[c]).start
        val end = (right.lastOrNull() ?: tokens[c]).end
        return WinWindow2(c, tokens[c], left, right, start, end, hitStart, hitEnd, mark)
    }

    /** 窗口原文切片：保留原始空白与标点，不做词元重拼。 */
    fun render(text: String, window: WinWindow2): String =
        if (window.mark == MarkW2.INVALID) "" else text.substring(window.start, window.end)

    /**
     * 重叠 / 相接窗合并：按起点排序，字符区间相交或端点相接合并为一段；
     * INVALID 与零长段剔除；合并段标记取两侧最严口径（非法 > 钳制 > 推定 > 正常）。
     */
    fun mergeWindows(windows: List<WinWindow2>): List<WinWindow2> {
        val valid = windows.filter { it.mark != MarkW2.INVALID && it.end > it.start }
        if (valid.isEmpty()) return emptyList()
        val sorted = valid.sortedBy { it.start }
        val out = ArrayList<WinWindow2>()
        var cur = sorted[0]
        for (w in sorted.drop(1)) {
            if (w.start <= cur.end) {
                val curCenter = listOfNotNull(cur.centerToken)
                val wCenter = listOfNotNull(w.centerToken)
                val union = (curCenter + wCenter + cur.left + cur.right + w.left + w.right)
                    .distinctBy { it.index }
                    .sortedBy { it.index }
                val left = union.filter { it.index < cur.center }
                val right = union.filter { it.index > cur.center }
                cur = WinWindow2(
                    center = cur.center,
                    centerToken = cur.centerToken,
                    left = left,
                    right = right,
                    start = minOf(cur.start, w.start),
                    end = maxOf(cur.end, w.end),
                    hitStart = cur.hitStart,
                    hitEnd = w.hitEnd,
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

    /** 中心词定位：命中起点落在词元内直取；落在空白缝按最近邻回退，记推定。 */
    private fun locateCenter(tokens: List<WinToken2>, hitStart: Int): CenterHit? {
        tokens.forEachIndexed { i, t ->
            if (hitStart >= t.start && hitStart < t.end) return CenterHit(i, false)
        }
        var left: Int = -1
        var right: Int = tokens.size
        tokens.forEachIndexed { i, t ->
            if (t.end <= hitStart) left = i
            if (t.start >= hitStart && right == tokens.size) right = i
        }
        return when {
            left >= 0 && right < tokens.size -> {
                val dl = hitStart - tokens[left].end
                val dr = tokens[right].start - hitStart
                CenterHit(if (dl <= dr) left else right, true)
            }
            left >= 0 -> CenterHit(left, true)
            right < tokens.size -> CenterHit(right, true)
            else -> null
        }
    }

    /** 中心定位临时回执：包内私有，不外露。 */
    private data class CenterHit(val index: Int, val assumed: Boolean)

    /** 标记轻重优先级：invalid > clamped > assumed > plain。 */
    private fun worst(a: MarkW2, b: MarkW2): MarkW2 {
        val rank = mapOf(MarkW2.PLAIN to 0, MarkW2.ASSUMED to 1, MarkW2.CLAMPED to 2, MarkW2.INVALID to 3)
        return if ((rank[a] ?: 0) >= (rank[b] ?: 0)) a else b
    }
}
