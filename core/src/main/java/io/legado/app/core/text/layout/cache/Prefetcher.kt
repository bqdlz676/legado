package io.legado.app.core.text.layout.cache

/**
 * 预取窗口规划器：按当前页展开 ±N 页邻居，跳过已缓存与越界页。
 *
 * 口径：单侧半径 N 由调用方注入（[window]）；邻居按阅读序在章间连续走动——
 * 章内序号越界时向相邻章借页；首章左侧、末章右侧不存在的邻居直接丢弃，不造虚页。
 * 本件只产出「待算引用」清单，不触发排版、不写缓存。
 *
 * @param window 单侧预取页数 N；0 表示不预取；负数按 0 兜底（配置误填不崩）。
 */
class Prefetcher(private val window: Int) {

    private val radius: Int = window.coerceAtLeast(0)

    /**
     * 规划待算清单。
     *
     * @param current 当前页引用。
     * @param pageCounts 章节序号 → 该章总页数；缺章视为无页。
     * @param cached 已缓存引用集合；命中即跳过。
     * @return 待算引用，按距当前页由近到远、同级先左后右排列；不含当前页本身。
     */
    fun plan(
        current: PageRef,
        pageCounts: Map<Int, Int>,
        cached: Set<PageRef>,
    ): List<PageRef> {
        if (radius == 0) return emptyList()
        val chapters = pageCounts.keys.sorted()
        val targets = mutableListOf<PageRef>()
        for (distance in 1..radius) {
            for (offset in intArrayOf(-distance, distance)) {
                val neighbor = walk(current, offset, chapters, pageCounts) ?: continue
                if (neighbor == current) continue
                if (neighbor in cached) continue
                targets += neighbor
            }
        }
        return targets
    }

    /** 按阅读序解析有符号偏移对应的邻居页；越界（无相邻章 / 序号不存在）返回 null。 */
    private fun walk(
        current: PageRef,
        offset: Int,
        chapters: List<Int>,
        counts: Map<Int, Int>,
    ): PageRef? {
        val currentCount = counts[current.chapterIndex] ?: return null
        val ord = current.pageOrdinal + offset
        if (ord in 0 until currentCount) return PageRef(current.chapterIndex, ord)

        if (offset > 0) {
            // 越过本章末尾：向后一章逐章借页，remaining 为下一章内的 0 基序号。
            var remaining = ord - currentCount
            var next = chapterAfter(current.chapterIndex, chapters)
            while (next != null && remaining >= 0) {
                val nextCount = counts[next] ?: break
                if (remaining < nextCount) return PageRef(next, remaining)
                remaining -= nextCount
                next = chapterAfter(next, chapters)
            }
            return null
        }

        // 越到本章开头之前：向前一章逐章借页，borrow 为距本章开头还差几页。
        var borrow = -ord
        var prev = chapterBefore(current.chapterIndex, chapters)
        while (prev != null && borrow > 0) {
            val prevCount = counts[prev] ?: break
            if (borrow <= prevCount) return PageRef(prev, prevCount - borrow)
            borrow -= prevCount
            prev = chapterBefore(prev, chapters)
        }
        return null
    }

    private fun chapterAfter(ch: Int, chapters: List<Int>): Int? {
        val idx = chapters.indexOf(ch)
        return chapters.getOrNull(idx + 1)
    }

    private fun chapterBefore(ch: Int, chapters: List<Int>): Int? {
        val idx = chapters.indexOf(ch)
        return if (idx > 0) chapters[idx - 1] else null
    }
}
