package io.legado.app.core.a2.snippet2

/**
 * 命中片段窗口与高亮区间内核（核心件）。
 *
 * 职责：窗口以命中为中心左右取词；重叠 / 相邻区间合并；区间裁剪到窗口内并剔除空段；
 * 命中按邻近度分组为多个片段窗口，超上限截断。纯函数，不持线程、不做 IO、不读文件。
 */
object SnippetCutter {

    /**
     * 以命中下标为中心取对称窗口；越界部分钳到文本边界。
     *
     * @param origin 命中下标。
     * @param textLen 文本长度；非正返回 [IntRange.EMPTY]。
     * @param radius 左右半径；负值按 0 处理，窗口只含命中本身。
     */
    fun windowAround(origin: Int, textLen: Int, radius: Int): IntRange {
        if (textLen <= 0) return IntRange.EMPTY
        val safeOrigin = origin.coerceIn(0, textLen - 1)
        val r = radius.coerceAtLeast(0)
        val start = (safeOrigin - r).coerceAtLeast(0)
        val end = (safeOrigin + r + 1).coerceAtMost(textLen)
        return start until end
    }

    /**
     * 合并重叠或相邻区间；区间反转（end <= start）先剔除。合并后区间标记取两者中更重者。
     */
    fun mergeOverlapping(ranges: List<HitRange>): List<HitRange> {
        val valid = ranges.filter { it.end > it.start }.sortedBy { it.start }
        if (valid.isEmpty()) return emptyList()

        val merged = mutableListOf<HitRange>()
        var current = valid.first()
        for (next in valid.drop(1)) {
            if (next.start <= current.end) {
                current = HitRange(
                    start = current.start,
                    end = maxOf(current.end, next.end),
                    mark = worstMark(current.mark, next.mark),
                )
            } else {
                merged.add(current)
                current = next
            }
        }
        merged.add(current)
        return merged
    }

    /**
     * 把区间裁剪到窗口 [window] 内；完全落在窗口外的区间剔除。被裁到边界的区间记 CLAMPED。
     */
    fun clipToWindow(ranges: List<HitRange>, window: IntRange): List<HitRange> {
        val lo = window.first
        val hi = window.last + 1
        return ranges.mapNotNull { range ->
            val start = maxOf(range.start, lo)
            val end = minOf(range.end, hi)
            if (end <= start) return@mapNotNull null
            val clipped = range.start < lo || range.end > hi
            HitRange(
                start = start,
                end = end,
                mark = if (clipped) Mark2.CLAMPED else range.mark,
            )
        }
    }

    /**
     * 一轮切片：排序命中 → 邻近分组 → 各组开窗、合并、裁剪 → 超上限截断。
     *
     * @param textLen 文本长度；非正判非法。
     * @param hits 命中区间列表。
     * @param radius 窗口左右半径。
     * @param maxWindows 保留窗口上限；负值不截断。
     */
    fun buildWindows(
        textLen: Int,
        hits: List<HitRange>,
        radius: Int,
        maxWindows: Int,
    ): SnippetResult {
        if (textLen <= 0) return SnippetResult(emptyList(), 0, invalid = true)
        if (hits.isEmpty()) return SnippetResult(emptyList(), 0, invalid = false)

        val valid = hits.filter { it.end > it.start }
        if (valid.isEmpty()) return SnippetResult(emptyList(), 0, invalid = true)

        val sorted = valid.sortedBy { it.start }
        val windows = mutableListOf<SnippetWindow>()
        var i = 0
        while (i < sorted.size) {
            val origin = sorted[i].start
            val slice = windowAround(origin, textLen, radius)
            val absorbed = mutableListOf<HitRange>()
            while (i < sorted.size && sorted[i].start < slice.last + 1) {
                absorbed.add(sorted[i])
                i += 1
            }
            val merged = mergeOverlapping(absorbed)
            val clipped = clipToWindow(merged, slice)
            windows.add(SnippetWindow(origin, slice.first, slice.last + 1, clipped))
        }

        val kept = if (maxWindows < 0) windows else windows.take(maxWindows)
        val dropped = windows.size - kept.size
        return SnippetResult(kept, dropped, invalid = false)
    }

    /** 窗口是否贴到文本边界（头 / 尾被钳）。 */
    fun windowClamped(origin: Int, textLen: Int, radius: Int): Boolean {
        if (textLen <= 0) return false
        val safeOrigin = origin.coerceIn(0, textLen - 1)
        val r = radius.coerceAtLeast(0)
        val headClamped = safeOrigin - r < 0
        val tailClamped = safeOrigin + r + 1 > textLen
        return headClamped || tailClamped
    }

    /** 标记轻重优先级：invalid > clamped > assumed > plain。 */
    private fun worstMark(a: Mark2, b: Mark2): Mark2 {
        val rank = mapOf(Mark2.PLAIN to 0, Mark2.ASSUMED to 1, Mark2.CLAMPED to 2, Mark2.INVALID to 3)
        return if ((rank[a] ?: 0) >= (rank[b] ?: 0)) a else b
    }
}
