package io.legado.app.core.a2.snippetx2

/**
 * 片段高亮内核：区间高亮标记插入、重叠区间合并、越界夹取、标记转义。
 *
 * 与既有 snippet2（命中片段窗口分组）职责分离：本包只做区间到标记串的插入与转义，
 * 不做邻近命中分组；纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局。
 */
object SnippetX2 {

    /** 默认开签 / 闭签。 */
    const val DEFAULT_OPEN: String = "<m>"
    const val DEFAULT_CLOSE: String = "</m>"

    /**
     * 合并重叠或端点相接区间；反转（end <= start）先剔除；合并段标记取最严口径。
     */
    fun mergeRanges(ranges: List<XRange2>): List<XRange2> {
        val valid = ranges.filter { it.end > it.start }.sortedBy { it.start }
        if (valid.isEmpty()) return emptyList()
        val out = ArrayList<XRange2>()
        var cur = valid[0]
        for (r in valid.drop(1)) {
            if (r.start <= cur.end) {
                cur = XRange2(
                    start = cur.start,
                    end = maxOf(cur.end, r.end),
                    mark = worst(cur.mark, r.mark),
                )
            } else {
                out.add(cur)
                cur = r
            }
        }
        out.add(cur)
        return out
    }

    /**
     * 越界夹取：区间钳回 [0, textLen]；被挪动过记 [MarkX2.CLAMPED]；夹空剔除。
     */
    fun clampRanges(ranges: List<XRange2>, textLen: Int): List<XRange2> {
        if (textLen <= 0) return emptyList()
        return ranges.mapNotNull { r ->
            val start = maxOf(0, minOf(r.start, textLen))
            val end = maxOf(0, minOf(r.end, textLen))
            if (end <= start) return@mapNotNull null
            val moved = r.start != start || r.end != end
            XRange2(start, end, if (moved) worst(r.mark, MarkX2.CLAMPED) else r.mark)
        }
    }

    /**
     * 区间标记插入主入口：夹取 → 合并 → 分段 → 正文侧转义 → 拼接成品串。
     *
     * @param text 原文
     * @param ranges 高亮区间列表
     * @param open 开签字面量
     * @param close 闭签字面量
     * @param escape 是否对正文侧的标记字面量做转义；高亮段内容原样保留
     */
    fun mark(
        text: String,
        ranges: List<XRange2>,
        open: String = DEFAULT_OPEN,
        close: String = DEFAULT_CLOSE,
        escape: Boolean = true,
    ): MarkedX2 {
        if (text.isEmpty()) return MarkedX2(emptyList(), "", 0, 0, MarkX2.INVALID)
        val len = text.length
        val clamped = clampRanges(ranges, len)
        val merged = mergeRanges(clamped)
        if (ranges.isNotEmpty() && merged.isEmpty()) {
            return MarkedX2(emptyList(), "", 0, 0, MarkX2.INVALID)
        }
        if (merged.isEmpty()) {
            return MarkedX2(listOf(XSegment2(text, false)), text, 0, 0, MarkX2.PLAIN)
        }

        var mark = MarkX2.PLAIN
        if (merged.any { it.mark == MarkX2.CLAMPED }) mark = MarkX2.CLAMPED

        val segments = ArrayList<XSegment2>()
        val sb = StringBuilder()
        var escTotal = 0
        var cursor = 0
        for (r in merged) {
            if (r.start > cursor) {
                val plain = text.substring(cursor, r.start)
                val escaped = escapePlain(plain, open, close, escape)
                escTotal += escaped.second
                segments.add(XSegment2(plain, false))
                sb.append(escaped.first)
            }
            val hit = text.substring(r.start, r.end)
            segments.add(XSegment2(hit, true))
            sb.append(open).append(hit).append(close)
            cursor = r.end
        }
        if (cursor < len) {
            val plain = text.substring(cursor, len)
            val escaped = escapePlain(plain, open, close, escape)
            escTotal += escaped.second
            segments.add(XSegment2(plain, false))
            sb.append(escaped.first)
        }
        return MarkedX2(segments, sb.toString(), merged.size, escTotal, mark)
    }

    /** 正文侧两道转义：先规避开签，再在结果上规避闭签。 */
    private fun escapePlain(plain: String, open: String, close: String, escape: Boolean): Pair<String, Int> {
        if (!escape) return plain to 0
        val (opened, n1) = MarkEscape2.escapeLiteral(plain, open)
        val (closed, n2) = MarkEscape2.escapeLiteral(opened, close)
        return closed to n1 + n2
    }

    /** 标记轻重优先级：invalid > clamped > assumed > plain。 */
    private fun worst(a: MarkX2, b: MarkX2): MarkX2 {
        val rank = mapOf(MarkX2.PLAIN to 0, MarkX2.ASSUMED to 1, MarkX2.CLAMPED to 2, MarkX2.INVALID to 3)
        return if ((rank[a] ?: 0) >= (rank[b] ?: 0)) a else b
    }
}
