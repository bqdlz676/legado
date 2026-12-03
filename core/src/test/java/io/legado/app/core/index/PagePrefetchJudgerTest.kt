package io.legado.app.core.index

import io.legado.app.core.index.PagePrefetchState.PAGE_COUNT_MAX
import io.legado.app.core.index.PagePrefetchState.PageRange
import io.legado.app.core.index.PagePrefetchState.RejectReason
import io.legado.app.core.index.PagePrefetchState.PrefetchEvent
import io.legado.app.core.index.PagePrefetchState.PrefetchResult
import io.legado.app.core.index.PagePrefetchState.ScrollDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PagePrefetchJudger] 页窗口预取方向判定纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：静止方向判定、前 / 后两侧预取窗、首页 / 末页耗尽与不越界、可见页
 * 去重与重叠留空、半径为零、总页数为零 / 为负 / 超上限、当前页 / 历史页越界、半径为负、
 * 拒绝态粘滞、事件转判、同输入幂等、上限边界值接纳、两侧窗不交叠。
 */
class PagePrefetchJudgerTest {

    private fun determinedOf(result: PrefetchResult) = result as PrefetchResult.Determined

    private fun rejectedOf(result: PrefetchResult) = result as PrefetchResult.Rejected

    @Test
    fun `总页数为零整体拒绝不按单页兜底`() {
        val result = PagePrefetchJudger.judge(totalPages = 0, currentPage = 0, previousPage = -1)

        val rejected = rejectedOf(result)
        assertEquals(PrefetchResult.RejectReason.TOTAL_PAGES_ZERO, rejected.reason)
        assertFalse(rejected.detail.isEmpty())
    }

    @Test
    fun `总页数为负整体拒绝`() {
        val result = PagePrefetchJudger.judge(totalPages = -3, currentPage = 0, previousPage = -1)

        val rejected = rejectedOf(result)
        assertEquals(PrefetchResult.RejectReason.TOTAL_PAGES_NEGATIVE, rejected.reason)
        assertEquals(-3, (rejected as PrefetchResult.TotalPagesNegativeRejected).totalPages)
    }

    @Test
    fun `当前页超出末页越界拒绝并留痕最大可用页`() {
        val result = PagePrefetchJudger.judge(totalPages = 5, currentPage = 9, previousPage = 1)

        val rejected = rejectedOf(result)
        assertEquals(PrefetchResult.RejectReason.PAGE_OUT_OF_BOUNDS, rejected.reason)
        val out = rejected as PrefetchResult.PageOutOfBoundsRejected
        assertEquals(9, out.requestedPage)
        assertEquals(4, out.maxPage)
    }

    @Test
    fun `当前页为负越界拒绝`() {
        val result = PagePrefetchJudger.judge(totalPages = 5, currentPage = -1, previousPage = 0)

        assertEquals(
            PrefetchResult.RejectReason.PAGE_OUT_OF_BOUNDS,
            rejectedOf(result).reason,
        )
    }

    @Test
    fun `上一静止页越界拒绝`() {
        val result = PagePrefetchJudger.judge(totalPages = 5, currentPage = 2, previousPage = 5)

        val rejected = rejectedOf(result)
        assertEquals(PrefetchResult.RejectReason.PREVIOUS_PAGE_OUT_OF_BOUNDS, rejected.reason)
        assertEquals(5, (rejected as PrefetchResult.PreviousPageOutOfBoundsRejected).previousPage)
    }

    @Test
    fun `页数超上限整体拒绝不截断尾部页`() {
        val result = PagePrefetchJudger.judge(
            totalPages = PAGE_COUNT_MAX + 1,
            currentPage = 0,
            previousPage = -1,
        )

        val rejected = rejectedOf(result)
        assertEquals(PrefetchResult.RejectReason.PAGE_COUNT_EXCEEDS_LIMIT, rejected.reason)
        val over = rejected as PrefetchResult.PageCountExceedsLimitRejected
        assertEquals(PAGE_COUNT_MAX + 1, over.pageCount)
        assertEquals(PAGE_COUNT_MAX, over.limit)
    }

    @Test
    fun `预取半径为负拒绝不按零兜底`() {
        val result = PagePrefetchJudger.judge(
            totalPages = 5,
            currentPage = 2,
            previousPage = 1,
            radius = -1,
        )

        val rejected = rejectedOf(result)
        assertEquals(PrefetchResult.RejectReason.RADIUS_NEGATIVE, rejected.reason)
        assertEquals(-1, (rejected as PrefetchResult.RadiusNegativeRejected).radius)
    }

    @Test
    fun `静止同页落静止态两侧窗皆空`() {
        val result = PagePrefetchJudger.judge(totalPages = 5, currentPage = 2, previousPage = 2)

        val state = determinedOf(result)
        assertEquals(ScrollDirection.STATIC, state.direction)
        assertTrue(state.forwardWindow.isEmpty)
        assertTrue(state.backwardWindow.isEmpty)
        assertEquals(2, state.visiblePage)
        assertEquals(PageRange.EMPTY, state.overlap)
    }

    @Test
    fun `首落位无历史按静止态处理`() {
        val result = PagePrefetchJudger.judge(totalPages = 5, currentPage = 0, previousPage = -1)

        val state = determinedOf(result)
        assertEquals(ScrollDirection.STATIC, state.direction)
        assertTrue(state.forwardWindow.isEmpty)
        assertTrue(state.backwardWindow.isEmpty)
    }

    @Test
    fun `向后翻判 FORWARD 并切出前后两侧窗`() {
        val result = PagePrefetchJudger.judge(totalPages = 5, currentPage = 2, previousPage = 1)

        val state = determinedOf(result)
        assertEquals(ScrollDirection.FORWARD, state.direction)
        assertEquals(PageRange(3, 3), state.forwardWindow)
        assertEquals(PageRange(1, 1), state.backwardWindow)
        assertFalse(state.forwardExhausted)
        assertFalse(state.backwardExhausted)
    }

    @Test
    fun `向前翻判 BACKWARD 并切出前后两侧窗`() {
        val result = PagePrefetchJudger.judge(totalPages = 5, currentPage = 1, previousPage = 2)

        val state = determinedOf(result)
        assertEquals(ScrollDirection.BACKWARD, state.direction)
        assertEquals(PageRange(2, 2), state.forwardWindow)
        assertEquals(PageRange(0, 0), state.backwardWindow)
    }

    @Test
    fun `首页前侧耗尽前窗为空后窗保留`() {
        val result = PagePrefetchJudger.judge(totalPages = 5, currentPage = 0, previousPage = 1)

        val state = determinedOf(result)
        assertTrue(state.backwardExhausted)
        assertTrue(state.backwardWindow.isEmpty)
        assertEquals(PageRange(1, 1), state.forwardWindow)
        assertFalse(state.forwardExhausted)
    }

    @Test
    fun `末页后侧耗尽后窗为空前窗保留`() {
        val result = PagePrefetchJudger.judge(totalPages = 5, currentPage = 4, previousPage = 3)

        val state = determinedOf(result)
        assertTrue(state.forwardExhausted)
        assertTrue(state.forwardWindow.isEmpty)
        assertEquals(PageRange(3, 3), state.backwardWindow)
        assertFalse(state.backwardExhausted)
    }

    @Test
    fun `边界预取窗不越全量页边界`() {
        val first = determinedOf(PagePrefetchJudger.judge(5, 0, 1))
        val last = determinedOf(PagePrefetchJudger.judge(5, 4, 3))

        assertTrue(first.backwardWindow.isEmpty || first.backwardWindow.first >= 0)
        assertEquals(0, first.model.currentPage)
        assertTrue(last.forwardWindow.isEmpty || last.forwardWindow.last <= 4)
        assertEquals(4, last.model.currentPage)
    }

    @Test
    fun `预取窗不含可见页且正常情形无重叠`() {
        val state = determinedOf(PagePrefetchJudger.judge(totalPages = 6, currentPage = 3, previousPage = 2))

        assertEquals(PageRange.EMPTY, state.overlap)
        assertFalse(state.forwardWindow.containsPage(state.visiblePage))
        assertFalse(state.backwardWindow.containsPage(state.visiblePage))
    }

    @Test
    fun `半径为零两侧窗皆空方向仍判出`() {
        val state = determinedOf(
            PagePrefetchJudger.judge(totalPages = 5, currentPage = 2, previousPage = 1, radius = 0),
        )

        assertEquals(ScrollDirection.FORWARD, state.direction)
        assertTrue(state.forwardWindow.isEmpty)
        assertTrue(state.backwardWindow.isEmpty)
    }

    @Test
    fun `同输入两次判定结论幂等`() {
        val first = PagePrefetchJudger.judge(totalPages = 5, currentPage = 2, previousPage = 1)
        val second = PagePrefetchJudger.judge(totalPages = 5, currentPage = 2, previousPage = 1)

        assertEquals(first, second)
    }

    @Test
    fun `拒绝态对后续事件粘滞不转出`() {
        val rejected = PagePrefetchJudger.judge(totalPages = 0, currentPage = 0, previousPage = -1)

        val afterSettled = PagePrefetchJudger.apply(rejected, PrefetchEvent.Settled(0, 1))
        val afterPages = PagePrefetchJudger.apply(rejected, PrefetchEvent.TotalPagesChanged(30))

        assertEquals(rejected, afterSettled)
        assertEquals(rejected, afterPages)
    }

    @Test
    fun `Settled 事件按新静止页对重判方向`() {
        val initial = determinedOf(
            PagePrefetchJudger.judge(totalPages = 5, currentPage = 1, previousPage = 2),
        )
        val next = PagePrefetchJudger.apply(initial, PrefetchEvent.Settled(1, 3))

        val state = determinedOf(next)
        assertEquals(ScrollDirection.FORWARD, state.direction)
        assertEquals(3, state.visiblePage)
    }

    @Test
    fun `总页数变化事件保留当前页重判`() {
        val initial = determinedOf(
            PagePrefetchJudger.judge(totalPages = 5, currentPage = 2, previousPage = 1),
        )
        val next = PagePrefetchJudger.apply(initial, PrefetchEvent.TotalPagesChanged(9))

        val state = determinedOf(next)
        assertEquals(9, state.model.totalPages)
        assertEquals(2, state.model.currentPage)
        assertEquals(ScrollDirection.FORWARD, state.direction)
    }

    @Test
    fun `页数上限边界值被接纳`() {
        val result = PagePrefetchJudger.judge(
            totalPages = PAGE_COUNT_MAX,
            currentPage = PAGE_COUNT_MAX - 1,
            previousPage = PAGE_COUNT_MAX - 2,
        )

        val state = determinedOf(result)
        assertEquals(ScrollDirection.FORWARD, state.direction)
        assertTrue(state.forwardExhausted)
    }

    @Test
    fun `前后两侧预取窗不交叠`() {
        val state = determinedOf(PagePrefetchJudger.judge(totalPages = 8, currentPage = 4, previousPage = 3))

        assertTrue(state.backwardWindow.isEmpty || state.backwardWindow.last < state.forwardWindow.first)
    }

    private fun PageRange.containsPage(page: Int): Boolean = !isEmpty && page in first..last
}
