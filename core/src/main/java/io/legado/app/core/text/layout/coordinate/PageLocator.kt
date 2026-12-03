package io.legado.app.core.text.layout.coordinate

/**
 * 页内定位：页序 / 页内行序 / 该行占据的字符区间。
 *
 * 与 [Ordinal] 互转经注入的 [PageLineTable]：表由分页包按实测行高装好，
 * 本层只做「区间含该字 → 回该行」「取行首字」的纯算术；猜不到就近页 / 行不补造，返 null。
 */
data class PageLocator(
    val pageOrdinal: Int,
    val lineInPage: Int,
    val span: SpanRange,
) {

    /** 定位落点取行首字；行区间为空时返 null，不猜行尾或行内某字。 */
    fun toOrdinal(): Ordinal? =
        if (span.start.compareTo(span.end) < 0) span.start else null

    companion object {

        /** 字 → 页行：在页行表中找包含该字的行；不命中返 null。 */
        fun fromOrdinal(
            ordinal: Ordinal,
            pageTable: PageLineTable,
            segmentTable: SegmentTable,
        ): PageLocator? = pageTable.locate(ordinal, segmentTable)
    }
}

/**
 * 页行表：每行一条实测字符区间，顺序由分页包给定；本层不改区间、不补空行、不合并断行。
 */
class PageLineTable(val entries: List<Entry>) {

    /** 一行的定位条目：页序、页内行序、该行半开区间。 */
    data class Entry(val pageOrdinal: Int, val lineInPage: Int, val span: SpanRange)

    /** 找包含该字的行；多行命中返表中最前一条；不命中返 null。 */
    fun locate(ordinal: Ordinal, segmentTable: SegmentTable): PageLocator? {
        for (e in entries) {
            if (e.span.contains(ordinal, segmentTable)) {
                return PageLocator(e.pageOrdinal, e.lineInPage, e.span)
            }
        }
        return null
    }

    /** 按页 / 行取条目；越界或无此行列返 null。 */
    fun entry(pageOrdinal: Int, lineInPage: Int): Entry? =
        entries.firstOrNull { it.pageOrdinal == pageOrdinal && it.lineInPage == lineInPage }
}
