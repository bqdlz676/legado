package io.legado.app.core.text.layout.linemap

import kotlin.math.ceil

/**
 * 单页区间：页码（1 基）、起止全局行号、首块序号。
 *
 * @property pageNo 页码（1 基）。
 * @property startLine 页首全局行号。
 * @property endLine 页末全局行号；末页不满页容量时取总行数。
 * @property firstBlockIndex 页首行落在块的 0 基序号。
 */
data class PageEntry(
    val pageNo: Int,
    val startLine: Int,
    val endLine: Int,
    val firstBlockIndex: Int,
)

/**
 * 分页结果：逐页区间、总行数、非法页容量 / 单页 / 超上限留痕。
 *
 * 〔口径〕页区间首尾相接：上一页末行 +1 = 下一页首行，无重叠无空页；末页不满也给
 * 完整起止行号。总行数少于一页时只有一页标 [singlePage]；页数超可注入上限标 [overCap]。
 * linesPerPage ≤0 判 [invalid] 回落默认容量，不抛。
 */
data class PageMap(
    val pages: List<PageEntry>,
    val totalLines: Int,
    val invalid: Boolean,
    val singlePage: Boolean,
    val overCap: Boolean,
) {

    companion object {
        /** 页容量非法时回落的默认每页行数。 */
        const val DEFAULT_LINES_PER_PAGE: Int = 25

        /** 可注入页数上限；超出标 [overCap] 但页区间照算完。 */
        const val DEFAULT_PAGE_CAP: Int = 20_000

        /**
         * 按页容量把全局行号切成逐页区间。
         *
         * @param numbering 全局行号编排结果。
         * @param linesPerPage 每页行数；≤0 判 [invalid] 回落 [DEFAULT_LINES_PER_PAGE]。
         * @param pageCap 页数上限，缺省 [DEFAULT_PAGE_CAP]。
         */
        fun pageMap(
            numbering: Numbering,
            linesPerPage: Int,
            pageCap: Int = DEFAULT_PAGE_CAP,
        ): PageMap {
            val invalid = linesPerPage <= 0
            val perPage = if (invalid) DEFAULT_LINES_PER_PAGE else linesPerPage

            if (numbering.empty) {
                return PageMap(pages = emptyList(), totalLines = 0, invalid = invalid,
                    singlePage = false, overCap = false)
            }

            val total = numbering.totalLines
            val singlePage = total <= perPage
            val pageCount = ceil(total.toDouble() / perPage).toInt()
            val overCap = pageCount > pageCap

            val pages = mutableListOf<PageEntry>()
            for (pageNo in 1..pageCount) {
                val start = (pageNo - 1) * perPage + 1
                val end = minOf(pageNo * perPage, total)
                val firstBlock = numbering.spans.first { start in it.startLine..it.endLine }
                pages.add(PageEntry(pageNo = pageNo, startLine = start, endLine = end,
                    firstBlockIndex = firstBlock.blockIndex))
            }
            return PageMap(pages = pages, totalLines = total, invalid = invalid,
                singlePage = singlePage, overCap = overCap)
        }
    }
}
