package io.legado.app.core.compare

import io.legado.app.core.compute.ColumnSide

/** 翻页方向：向前一页 / 向后一页。 */
enum class PageDirection {
    /** 上一页（向开篇方向）。 */
    Prev,

    /** 下一页（向文末方向）。 */
    Next,
}

/**
 * 双列独立滚动 / 翻页状态机（不可变纯数据 + 纯函数决策）。
 *
 * 规格 :68「两列独立滚动——左列翻左、右列翻右，各翻各的」：左列翻页只改左列页码，
 * 右列页码原样带回；右列翻页同理，互不串位。两侧页码各自夹取到 `[0, count-1]`，
 * 越界停在首页 / 末页边界，不产生负页或超末页。
 *
 * @param leftPage 左列当前页（0 起始）。
 * @param rightPage 右列当前页（0 起始）。
 * @param leftCount 左列总页数；≤ 0 视为无内容，页码固定 0 且不可翻。
 * @param rightCount 右列总页数；≤ 0 同上。
 */
data class CompareScrollState(
    val leftPage: Int,
    val rightPage: Int,
    val leftCount: Int,
    val rightCount: Int,
) {

    /** 翻页：只动目标列，另一列页码与两侧总页数原样保留。 */
    fun turn(side: ColumnSide, direction: PageDirection): CompareScrollState {
        val target = currentPage(side)
        val count = pageCount(side)
        val turned = when (direction) {
            PageDirection.Next -> (target + 1).coerceAtMost(lastPage(count))
            PageDirection.Prev -> (target - 1).coerceAtLeast(0)
        }
        return when (side) {
            ColumnSide.Left -> copy(leftPage = turned)
            ColumnSide.Right -> copy(rightPage = turned)
        }
    }

    /** 目标列在给定方向上是否还能翻；无内容 / 已到边界返回 false。 */
    fun canTurn(side: ColumnSide, direction: PageDirection): Boolean {
        val target = currentPage(side)
        val count = pageCount(side)
        if (count <= 0) return false
        return when (direction) {
            PageDirection.Next -> target < lastPage(count)
            PageDirection.Prev -> target > 0
        }
    }

    private fun currentPage(side: ColumnSide): Int =
        if (side == ColumnSide.Left) leftPage else rightPage

    private fun pageCount(side: ColumnSide): Int =
        if (side == ColumnSide.Left) leftCount else rightCount

    /** 末页下标：无内容时为 0（页码不越界即可）。 */
    private fun lastPage(count: Int): Int = if (count <= 0) 0 else count - 1

    companion object {
        /** 初始态：两侧均停在首页，总页数由接线层按章节内容回传。 */
        fun initial(leftCount: Int, rightCount: Int): CompareScrollState =
            CompareScrollState(
                leftPage = 0,
                rightPage = 0,
                leftCount = leftCount,
                rightCount = rightCount,
            )
    }
}
