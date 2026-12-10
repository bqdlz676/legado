package io.legado.app.core.index

import io.legado.app.core.index.IndexPageWindowState.ClampDirection
import io.legado.app.core.index.IndexPageWindowState.EntryRange
import io.legado.app.core.index.IndexPageWindowState.RejectReason
import io.legado.app.core.index.IndexPageWindowState.WindowEvent
import io.legado.app.core.index.IndexPageWindowState.WindowState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [IndexPageWindow] 名物索引分页窗口与预取区间纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：单页全容 / 多页区间、首页末页边界、预取不越全量边界、跳页钳末页、
 * 条目减少钳回、页大小上下限与非正拒绝、总数为负拒绝、空集、同输入幂等、合法页大小边界值、
 * 连续跳页与钳回标注、拒绝态粘滞。
 */
class IndexPageWindowTest {

    private fun multiOf(state: WindowState) = state as WindowState.MultiPage

    private fun singleOf(state: WindowState) = state as WindowState.SinglePage

    private fun clampedOf(state: WindowState) = state as WindowState.Clamped

    private fun rejectedOf(state: WindowState) = state as WindowState.Rejected

    private fun prefetchOf(state: WindowState) = state as WindowState.PrefetchExtended

    @Test
    fun `空集返回空态且预取扩展后仍为空态`() {
        val state = IndexPageWindow.open(pageSize = 20, currentPage = 0, totalEntries = 0)

        assertTrue(state is WindowState.Empty)
        assertEquals(0, (state as WindowState.Empty).model.totalEntries)
        assertEquals(state, IndexPageWindow.extendPrefetch(state))
    }

    @Test
    fun `单页全容整批落在同一可见区间`() {
        val state = IndexPageWindow.open(pageSize = 20, currentPage = 0, totalEntries = 15)

        val single = singleOf(state)
        assertEquals(EntryRange(0, 14), single.visible)
        assertEquals(0, single.model.currentPage)
    }

    @Test
    fun `多页可见区间按页大小切分`() {
        val state = IndexPageWindow.open(pageSize = 20, currentPage = 1, totalEntries = 55)

        val multi = multiOf(state)
        assertEquals(3, multi.totalPages)
        assertEquals(EntryRange(20, 39), multi.visible)
    }

    @Test
    fun `首页边界可见区间从 0 起`() {
        val state = IndexPageWindow.open(pageSize = 20, currentPage = 0, totalEntries = 55)

        assertEquals(EntryRange(0, 19), multiOf(state).visible)
    }

    @Test
    fun `末页边界可见区间收在总数减一`() {
        val state = IndexPageWindow.open(pageSize = 20, currentPage = 2, totalEntries = 55)

        assertEquals(EntryRange(40, 54), multiOf(state).visible)
    }

    @Test
    fun `预取首页不向后越全量边界`() {
        val state = IndexPageWindow.open(pageSize = 20, currentPage = 0, totalEntries = 55)
        val extended = prefetchOf(IndexPageWindow.extendPrefetch(state))

        assertEquals(EntryRange(0, 39), extended.prefetch)
        assertEquals(EntryRange(0, 19), extended.visible)
    }

    @Test
    fun `预取末页不向前越全量边界`() {
        val state = IndexPageWindow.open(pageSize = 20, currentPage = 2, totalEntries = 55)
        val extended = prefetchOf(IndexPageWindow.extendPrefetch(state))

        assertEquals(EntryRange(20, 54), extended.prefetch)
    }

    @Test
    fun `中间页预取覆盖前后各一页`() {
        val state = IndexPageWindow.open(pageSize = 20, currentPage = 2, totalEntries = 100)
        val extended = prefetchOf(IndexPageWindow.extendPrefetch(state))

        assertEquals(EntryRange(20, 79), extended.prefetch)
    }

    @Test
    fun `跳页超出末页钳到末页并显式标注`() {
        val state = IndexPageWindow.open(pageSize = 20, currentPage = 9, totalEntries = 55)

        val clamped = clampedOf(state)
        assertTrue(clamped.clamped)
        assertEquals(ClampDirection.TO_LAST_PAGE, clamped.direction)
        assertEquals(9, clamped.requestedPage)
        assertEquals(2, clamped.actualPage)
        assertEquals(EntryRange(40, 54), clamped.visible)
    }

    @Test
    fun `负页号钳到首页并标注方向`() {
        val state = IndexPageWindow.open(pageSize = 20, currentPage = -4, totalEntries = 55)

        val clamped = clampedOf(state)
        assertTrue(clamped.clamped)
        assertEquals(ClampDirection.TO_FIRST_PAGE, clamped.direction)
        assertEquals(-4, clamped.requestedPage)
        assertEquals(0, clamped.actualPage)
    }

    @Test
    fun `条目收缩到不足当前页时钳回末页`() {
        val opened = IndexPageWindow.open(pageSize = 20, currentPage = 2, totalEntries = 60)
        assertEquals(3, multiOf(opened).totalPages)

        val rebased = IndexPageWindow.rebase(multiOf(opened).model, totalEntries = 25)

        val clamped = clampedOf(rebased)
        assertTrue(clamped.clamped)
        assertEquals(ClampDirection.TO_LAST_PAGE, clamped.direction)
        assertEquals(1, clamped.actualPage)
        assertEquals(EntryRange(20, 24), clamped.visible)
    }

    @Test
    fun `条目增长保留当前页号`() {
        val opened = IndexPageWindow.open(pageSize = 20, currentPage = 0, totalEntries = 30)
        val rebased = IndexPageWindow.rebase(multiOf(opened).model, totalEntries = 90)

        val multi = multiOf(rebased)
        assertEquals(5, multi.totalPages)
        assertEquals(0, multi.model.currentPage)
        assertEquals(EntryRange(0, 19), multi.visible)
    }

    @Test
    fun `页大小低于下限拒绝`() {
        val state = IndexPageWindow.open(pageSize = 19, currentPage = 0, totalEntries = 30)

        val rejected = rejectedOf(state)
        assertEquals(RejectReason.PAGE_SIZE_INVALID, rejected.reason)
        assertFalse(rejected.detail.isEmpty())
    }

    @Test
    fun `页大小高于上限拒绝`() {
        val state = IndexPageWindow.open(pageSize = 201, currentPage = 0, totalEntries = 30)

        assertEquals(RejectReason.PAGE_SIZE_INVALID, rejectedOf(state).reason)
    }

    @Test
    fun `页大小非正拒绝`() {
        val state = IndexPageWindow.open(pageSize = 0, currentPage = 0, totalEntries = 30)

        assertEquals(RejectReason.PAGE_SIZE_INVALID, rejectedOf(state).reason)
    }

    @Test
    fun `总数为负拒绝且不按空集兜底`() {
        val state = IndexPageWindow.open(pageSize = 20, currentPage = 0, totalEntries = -3)

        val rejected = rejectedOf(state)
        assertEquals(RejectReason.TOTAL_COUNT_NEGATIVE, rejected.reason)
        assertFalse(state is WindowState.Empty)
    }

    @Test
    fun `页大小边界合法值被接纳`() {
        val low = IndexPageWindow.open(pageSize = 20, currentPage = 0, totalEntries = 20)
        val high = IndexPageWindow.open(pageSize = 200, currentPage = 0, totalEntries = 200)

        assertFalse(low is WindowState.Rejected)
        assertFalse(high is WindowState.Rejected)
        assertEquals(EntryRange(0, 19), singleOf(low).visible)
        assertEquals(EntryRange(0, 199), singleOf(high).visible)
    }

    @Test
    fun `同输入两次开窗结论幂等`() {
        val first = IndexPageWindow.open(pageSize = 20, currentPage = 1, totalEntries = 55)
        val second = IndexPageWindow.open(pageSize = 20, currentPage = 1, totalEntries = 55)

        assertEquals(first, second)
    }

    @Test
    fun `连续向后翻页到末页后再翻钳回末页`() {
        var state: WindowState = IndexPageWindow.open(pageSize = 20, currentPage = 0, totalEntries = 55)
        state = IndexPageWindow.next(multiOf(state).model)
        assertEquals(1, multiOf(state).model.currentPage)

        state = IndexPageWindow.next(multiOf(state).model)
        assertEquals(2, multiOf(state).model.currentPage)

        state = IndexPageWindow.next(multiOf(state).model)
        val clamped = clampedOf(state)
        assertTrue(clamped.clamped)
        assertEquals(2, clamped.actualPage)
    }

    @Test
    fun `首页向前翻钳到首页`() {
        val state = IndexPageWindow.open(pageSize = 20, currentPage = 0, totalEntries = 55)
        val prev = IndexPageWindow.prev(multiOf(state).model)

        val clamped = clampedOf(prev)
        assertTrue(clamped.clamped)
        assertEquals(ClampDirection.TO_FIRST_PAGE, clamped.direction)
        assertEquals(0, clamped.actualPage)
    }

    @Test
    fun `拒绝态对后续事件粘滞不转出`() {
        val rejected = IndexPageWindow.open(pageSize = 5, currentPage = 0, totalEntries = 30)

        val afterGoto = IndexPageWindow.apply(rejected, WindowEvent.GotoPage(2))
        val afterEntries = IndexPageWindow.apply(rejected, WindowEvent.EntriesChanged(90))

        assertEquals(rejected, afterGoto)
        assertEquals(rejected, afterEntries)
    }

    @Test
    fun `空集收到条目变化事件后开窗`() {
        val empty = IndexPageWindow.open(pageSize = 20, currentPage = 0, totalEntries = 0)
        val state = IndexPageWindow.apply(empty, WindowEvent.EntriesChanged(30))

        val multi = multiOf(state)
        assertEquals(2, multi.totalPages)
        assertEquals(EntryRange(0, 19), multi.visible)
    }

    @Test
    fun `事件展开预取返回预取扩展态`() {
        val state = IndexPageWindow.open(pageSize = 20, currentPage = 1, totalEntries = 55)
        val extended = IndexPageWindow.apply(state, WindowEvent.ExpandPrefetch)

        val prefetch = prefetchOf(extended)
        assertEquals(EntryRange(0, 54), prefetch.prefetch)
    }
}
