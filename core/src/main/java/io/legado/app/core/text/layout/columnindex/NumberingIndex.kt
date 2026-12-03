package io.legado.app.core.text.layout.columnindex

/**
 * 单章全书列号区间：0 基章序号 + 起止全书列号（1 基闭区间）。
 *
 * @property chapterIndex 章在入参表中的 0 基序号。
 * @property startCol 本章首列全书列号；跳过的非法章为 0。
 * @property endCol 本章末列全书列号；跳过的非法章为 0。
 * @property invalid 本章列数非法，未参与编号接续。
 */
data class ChapterColRange(
    val chapterIndex: Int,
    val startCol: Long,
    val endCol: Long,
    val invalid: Boolean,
)

/**
 * 全书连续列号编排结果：逐章列号区间、总列数、空集 / 超上限留痕。
 *
 * 〔口径〕列号从 1 起跨章累加，相邻章首尾相接（上一章末列 +1 = 下一章首列），
 * 全程不出现 0 或负数；非法章贡献 0 列并跳过，其余章仍连续不断号。空章列表标
 * [empty] 返空；章数超可注入上限标 [overCap]，但列号照算完不截断——截断会让跨章
 * 接续的书签基准整体错位。
 *
 * @property ranges 逐章区间；非法章落在表内但起止为 0、[invalid] 置真。
 * @property totalCols 全书总列数（正 Long，防列数累加回绕）。
 * @property empty 入参章列表为空。
 * @property overCap 章数超出注入上限，但表已算完。
 */
data class NumberingIndex(
    val ranges: List<ChapterColRange>,
    val totalCols: Long,
    val empty: Boolean,
    val overCap: Boolean,
) {

    companion object {
        /** 默认章数上限；超出标 [overCap] 但不截断编号。 */
        const val DEFAULT_CHAPTER_CAP: Int = 50_000

        /**
         * 给每章编排全书连续列号。
         *
         * @param cols 章内列信息表。
         * @param cap 章数上限，缺省 [DEFAULT_CHAPTER_CAP]。
         */
        fun numbering(cols: List<ColSpan>, cap: Int = DEFAULT_CHAPTER_CAP): NumberingIndex {
            if (cols.isEmpty()) {
                return NumberingIndex(ranges = emptyList(), totalCols = 0L, empty = true, overCap = false)
            }

            val overCap = cols.size > cap
            val ranges = mutableListOf<ChapterColRange>()
            var cursor = 1L
            cols.forEachIndexed { index, span ->
                if (span.invalid) {
                    // 非法章不占列位：跳过而不是补零列号，后续章号不得留断层。
                    ranges += ChapterColRange(chapterIndex = index, startCol = 0L, endCol = 0L, invalid = true)
                    return@forEachIndexed
                }
                val start = cursor
                val end = start + span.colCount - 1
                ranges += ChapterColRange(chapterIndex = index, startCol = start, endCol = end, invalid = false)
                cursor = end + 1
            }

            val total = cursor - 1
            // 不变量：首个有效章首列必为 1；末个有效章末列必等于总列数。
            val valid = ranges.filterNot { it.invalid }
            if (valid.isNotEmpty()) {
                check(valid.first().startCol == 1L) { "首章首列必须为 1" }
                check(valid.last().endCol == total) { "末列必须等于总列数" }
            }
            return NumberingIndex(ranges = ranges, totalCols = total, empty = false, overCap = overCap)
        }
    }
}
