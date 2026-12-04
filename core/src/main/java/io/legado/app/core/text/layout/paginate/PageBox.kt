package io.legado.app.core.text.layout.paginate

/**
 * 一页落版：本页行列 + 全局序号区间 + 纵向占用 + 章节归属 + 超页高标记。
 *
 * 坐标口径：[yStart]/[yEnd] 相对正文区顶部（页眉与上边距由渲染层另加偏移），
 * [yEnd] − [yStart] 为本页实际占用高（含行距），不含未用余量。
 *
 * @property pageIndex 页序号，0 起，按落版顺序递增。
 * @property lines 本页行列，顺序与原文一致。
 * @property firstLineOrdinal 本页首行在输入行列中的全局序号（0 起）。
 * @property lastLineOrdinal 本页末行全局序号（含）。
 * @property yStart 本页首行顶部 y（正文区坐标，恒 0 起排）。
 * @property yEnd 本页末行底部 y（正文区坐标）。
 * @property chapterIndex 本页归属章节；取首行章节，跨章页不拆分，留首章。
 * @property oversize 单行高度超出可用高、独占一页的标记；该页不并其他行。
 */
data class PageBox(
    val pageIndex: Int,
    val lines: List<PagedLine>,
    val firstLineOrdinal: Int,
    val lastLineOrdinal: Int,
    val yStart: Int,
    val yEnd: Int,
    val chapterIndex: Int?,
    val oversize: Boolean,
) {
    /** 本页行数。 */
    val lineCount: Int get() = lines.size

    /** 本页纵向占用高（含行距）。 */
    val occupiedHeight: Int get() = yEnd - yStart
}
