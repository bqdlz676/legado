package io.legado.app.core.reading.pagecache.key

/**
 * 跨章页区间：闭区间 [start, end]，两端均为 [PageKey]；不可变纯数据。
 *
 * 〔口径〕
 * - 起晚于止时 [of] 自动交换为小者在前，与既有 select 区间归一化同系；任一端非法
 *   → [Invalid]，区间判定一律返 false。
 * - [contains] 闭区间包含（含两端点）；非法入参键返 false。
 * - [length]：同章为覆盖页数（含两端）；跨章为覆盖章数（含两端）。跨章精确页数需
 *   各章页数表，本层不持有分页结果，需要精确值时用 [lengthWithSizes] 由调用方注入。
 * - [lengthWithSizes] 遇到缺章尺寸不猜：返已累计到上一章的页数，交上层判失档。
 */
data class PageSpan(val start: PageKey, val end: PageKey, val valid: Boolean) {

    /** 闭区间包含；区间非法或键非法返 false。 */
    fun contains(key: PageKey): Boolean {
        if (!valid || !key.valid) return false
        return !KeyOrder.isBefore(key, start) && !KeyOrder.isAfter(key, end)
    }

    /** 覆盖长度：同章计页、跨章计章；非法区间返 0。 */
    val length: Int
        get() {
            if (!valid) return 0
            if (start.chapter == end.chapter) return end.page - start.page + 1
            return end.chapter - start.chapter + 1
        }

    /**
     * 跨章精确页数：[chapterPages] 为各章页数表，下标即章序。
     * 首章从起页计到章尾、末章从章首计到止页、中间章全章计入；缺章尺寸返已累计值。
     */
    fun lengthWithSizes(chapterPages: List<Int>): Int {
        if (!valid) return 0
        if (start.chapter == end.chapter) return end.page - start.page + 1
        var total = 0
        for (chapter in start.chapter..end.chapter) {
            val size = chapterPages.getOrNull(chapter) ?: return total
            total += when {
                chapter == start.chapter -> size - start.page
                chapter == end.chapter -> end.page + 1
                else -> size
            }
        }
        return total
    }

    companion object {
        val Invalid: PageSpan = PageSpan(PageKey.Invalid, PageKey.Invalid, false)

        /** 组装并归一化；任一端非法返 [Invalid]，交叉端点自动交换。 */
        fun of(a: PageKey, b: PageKey): PageSpan {
            if (!a.valid || !b.valid) return Invalid
            val swapped = KeyOrder.isAfter(a, b)
            val start = if (swapped) b else a
            val end = if (swapped) a else b
            return PageSpan(start, end, true)
        }
    }
}
