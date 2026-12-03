package io.legado.app.core.text.layout.columnindex

/**
 * 跨章增删列后的列号重排结果：逐章新区间、总列数、边界留痕与被重排章数。
 *
 * 〔口径〕fromChapter 及之后的章列数整体平移 deltaCols（加列为正、删列为负），
 * 重排后列号仍从 1 连续编排；平移后某章列数 ≤0 判 [invalid] 跳过该章，其余章
 * 接续不断号——断号会让书签按旧列号跳错章。fromChapter 越界钳到首 / 末章标
 * [clamped]。本件只改列号编排，不触碰视口平移与边界吸附（归 columnsweep 单）。
 *
 * @property ranges 重排后逐章区间；跳过章起止为 0、[ChapterColRange.invalid] 置真。
 * @property totalCols 重排后总列数（正 Long）。
 * @property clamped fromChapter 越界被钳到首 / 末章。
 * @property invalidChapters 本轮新被删垮跳过的章数（旧表本就非法的不重复计）。
 * @property renumberedChapters 落在平移段（fromChapter 起）的章数。
 */
data class Renum(
    val ranges: List<ChapterColRange>,
    val totalCols: Long,
    val clamped: Boolean,
    val invalidChapters: Int,
    val renumberedChapters: Int,
) {

    companion object {

        /**
         * 在旧编号表上对平移段做列数增减并重新连续编号。
         *
         * @param oldIndex 上一趟全书列号编排结果。
         * @param fromChapter 0 基起始章；越界钳首 / 末章。
         * @param deltaCols 平移段列数增减量；使某章列数 ≤0 则跳过该章。
         */
        fun renum(oldIndex: NumberingIndex, fromChapter: Int, deltaCols: Int): Renum {
            if (oldIndex.empty) {
                return Renum(emptyList(), totalCols = 0L, clamped = false,
                    invalidChapters = 0, renumberedChapters = 0)
            }

            val last = oldIndex.ranges.lastIndex
            var anchor = fromChapter
            var clamped = false
            if (anchor < 0) {
                anchor = 0
                clamped = true
            }
            if (anchor > last) {
                anchor = last
                clamped = true
            }

            val rebuilt = mutableListOf<ChapterColRange>()
            var invalidChapters = 0
            var cursor = 1L

            oldIndex.ranges.forEachIndexed { index, range ->
                val oldCount = if (range.invalid) 0L else range.endCol - range.startCol + 1L
                val shifted = index >= anchor
                val newCount = if (shifted) oldCount + deltaCols else oldCount
                val dropped = newCount <= 0

                if (dropped) {
                    // 只记本轮新被删垮的章；旧表本就非法的章不重复计入统计。
                    if (!range.invalid) invalidChapters += 1
                    rebuilt += ChapterColRange(chapterIndex = index, startCol = 0L, endCol = 0L, invalid = true)
                    return@forEachIndexed
                }

                val start = cursor
                val end = start + newCount - 1
                rebuilt += ChapterColRange(chapterIndex = index, startCol = start, endCol = end, invalid = false)
                cursor = end + 1
            }

            val total = cursor - 1
            val valid = rebuilt.filterNot { it.invalid }
            if (valid.isNotEmpty()) {
                check(valid.first().startCol == 1L) { "重排后首列必须为 1" }
                check(valid.last().endCol == total) { "重排后末列必须等于总列数" }
            }

            return Renum(
                ranges = rebuilt,
                totalCols = total,
                clamped = clamped,
                invalidChapters = invalidChapters,
                renumberedChapters = oldIndex.ranges.size - anchor,
            )
        }
    }
}
