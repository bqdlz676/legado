package io.legado.app.core.text.layout.paginate

/**
 * 行 ↔ 页映射：全局行序号查页号、页号查首行序号，两向互逆；另出 0..1 阅读进度。
 *
 * 〔互逆口径〕页列按序号连续递增，[ordinalToPage] 二分定位；[pageToFirstLine] 直取页首。
 * 对任意合法页 p：`ordinalToPage(pageToFirstLine(p)) == p`；
 * 对任意合法序号 o：`pageToFirstLine(ordinalToPage(o)) <= o`，且落在该页区间内。
 *
 * 〔进度口径〕[progressOf] 按行光标在全行列上归一：首行 0.0、末行 1.0；
 * 页内细分（翻页动画位置）归上层，本件不出页内比例。
 */
class FlowMapping private constructor(private val result: PaginationResult) {

    private val pages: List<PageBox> = result.pages

    /** 序号 → 页号；越界或空结果返 null，不夹到首末页。 */
    fun ordinalToPage(ordinal: Int): Int? {
        if (ordinal < 0 || ordinal >= result.lineCount) return null
        var lo = 0
        var hi = pages.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            val box = pages[mid]
            when {
                ordinal < box.firstLineOrdinal -> hi = mid - 1
                ordinal > box.lastLineOrdinal -> lo = mid + 1
                else -> return box.pageIndex
            }
        }
        return null
    }

    /** 页号 → 首行全局序号；页号越界返 null。 */
    fun pageToFirstLine(pageIndex: Int): Int? {
        if (pageIndex < 0 || pageIndex >= pages.size) return null
        return pages[pageIndex].firstLineOrdinal
    }

    /**
     * 行光标进度，返回 0.0..1.0；空输入 0.0，单行 1.0，越界夹到端点。
     */
    fun progressOf(ordinal: Int): Double {
        val total = result.lineCount
        if (total == 0) return 0.0
        if (total == 1) return 1.0
        if (ordinal <= 0) return 0.0
        if (ordinal >= total) return 1.0
        return ordinal.toDouble() / (total - 1)
    }

    companion object {
        /** 由分页结果派生映射；结果不变则映射不变。 */
        fun of(result: PaginationResult): FlowMapping = FlowMapping(result)
    }
}
