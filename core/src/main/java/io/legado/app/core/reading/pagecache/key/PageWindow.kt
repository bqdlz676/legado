package io.legado.app.core.reading.pagecache.key

/**
 * 以当前页为中心的章内窗口：前 [back] 页、后 [forward] 页；边界按本章总页数夹取，
 * 越界不回绕（章首前一页不绕到章尾，章尾后一页不绕到章首）。
 *
 * 〔口径〕
 * - [pagesInChapter] ≤ 0 视为空拓扑，返空表；中心非法返空表。
 * - 窗口只在章内展开：跨章邻页由预取计划层处理，本层不跨章补位。
 * - 回表按章内页序升序；中心合法且拓扑非空时一定在表内。
 * - [back] / [forward] 负值夹到 0，不抛异常。
 */
object PageWindow {

    fun of(
        center: PageKey,
        back: Int,
        forward: Int,
        pagesInChapter: Int,
    ): List<PageKey> {
        if (!center.valid || pagesInChapter <= 0) return emptyList()
        val backCount = back.coerceAtLeast(0)
        val forwardCount = forward.coerceAtLeast(0)
        val lo = (center.page - backCount).coerceIn(0, pagesInChapter - 1)
        val hi = (center.page + forwardCount).coerceIn(0, pagesInChapter - 1)
        val out = ArrayList<PageKey>()
        for (page in lo..hi) out.add(PageKey.of(center.chapter, page))
        return out
    }
}
