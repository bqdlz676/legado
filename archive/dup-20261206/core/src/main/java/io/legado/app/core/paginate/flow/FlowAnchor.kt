package io.legado.app.core.paginate.flow

import io.legado.app.core.paginate.pager.PageSlice

/**
 * 流锚点：定位到「某一章 + 跨章全局行号」。
 *
 * @param chapter 归属章序号（0 起始）
 * @param line 跨章全局行号（0 起始，与 [PageSlice.startLine] 同口径）；不是章内偏移
 */
data class FlowAnchor(val chapter: Int, val line: Int)

/**
 * 正向定位：页号 → 锚点。
 *
 * @param page 页序号（0 起始）
 * @param slices 全局页表
 * @param chapterOfPage 页号 → 归属章序号的查询回调（由 [ChapterFlow] 注入）
 * @return 锚点；页号越界 / 页表为空返回 `null`，不抛异常
 */
fun anchorOf(
    page: Int,
    slices: List<PageSlice>,
    chapterOfPage: (Int) -> Int,
): FlowAnchor? {
    val slice = slices.getOrNull(page) ?: return null
    return FlowAnchor(chapter = chapterOfPage(page), line = slice.startLine)
}

/**
 * 反向定位：锚点 → 页号。
 *
 * 先按全局行号找包含该行的切片；再做章序一致性校验——锚点记录的章须与该页归属章相符，
 * 不符视为锚点失配返回 `null`。找不到 / 越界一律 `null`，不崩、不猜落点。
 *
 * @param a 待定位锚点
 * @param slices 全局页表
 * @param chapterOfPage 页号 → 归属章序号的查询回调
 * @return 页序号；失配或越界返回 `null`
 */
fun pageOfAnchor(
    a: FlowAnchor,
    slices: List<PageSlice>,
    chapterOfPage: (Int) -> Int,
): Int? {
    val candidate = slices.indexOfFirst { a.line >= it.startLine && a.line < it.endLine }
    if (candidate < 0) return null
    if (chapterOfPage(candidate) != a.chapter) return null
    return candidate
}
