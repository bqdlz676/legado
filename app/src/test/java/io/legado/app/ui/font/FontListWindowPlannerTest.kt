package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体选择列表虚拟分页窗口规划器单测（WB77）。
 *
 * 覆盖：首页窗口、末页窗口、中间页、按锚点定位页、锚点第 0 项、锚点最末项、越界请求钳回
 * （上界 / 下界）、页大小 0 拒绝、空列表空窗口、单元素列表、预取区间回报、幂等、页大小正好整除、
 * 锚点越界拒绝、相邻页切换、大列表抽样、列表长度为负拒绝、页大小超上限拒绝、预取不缩主窗口、
 * 拒绝态粘滞、首页预取不越下界。纯 JVM 驱动 [FontListWindowPlanner]，不依赖 Robolectric 与 Android 框架。
 */
class FontListWindowPlannerTest {

    private fun fail(message: String): Nothing = throw AssertionError(message)

    private fun windowOf(state: FontListWindowState): FontListWindow = when (state) {
        is FontListWindowState.Located -> state.window
        is FontListWindowState.Anchored -> state.window
        is FontListWindowState.Clamped -> state.window
        is FontListWindowState.Rejected -> fail("期望成功态，实际拒绝：${state.detail}")
    }

    private fun rejectedOf(state: FontListWindowState): FontListWindowState.Rejected = when (state) {
        is FontListWindowState.Rejected -> state
        else -> fail("期望拒绝态，实际：$state")
    }

    @Test
    fun `首页窗口落在第 0 页闭区间`() {
        val state = FontListWindowPlanner.openFirstPage(pageSize = 10, listLength = 25)
        val window = windowOf(state)
        assertEquals(0, window.first)
        assertEquals(9, window.last)
        assertEquals(10, window.size)
    }

    @Test
    fun `末页窗口由最末锚项定位`() {
        val state = FontListWindowPlanner.locateByAnchor(anchorIndex = 24, pageSize = 10, listLength = 25)
        val anchored = state as? FontListWindowState.Anchored ?: fail("期望 Anchored 态")
        assertEquals(24, anchored.anchorIndex)
        assertEquals(20, anchored.window.first)
        assertEquals(24, anchored.window.last)
        assertEquals(5, anchored.window.size)
    }

    @Test
    fun `中间页锚项落在第二页`() {
        val state = FontListWindowPlanner.locateByAnchor(anchorIndex = 12, pageSize = 10, listLength = 25)
        val window = windowOf(state)
        assertEquals(10, window.first)
        assertEquals(19, window.last)
    }

    @Test
    fun `锚项压页边界仍归所在页`() {
        val state = FontListWindowPlanner.locateByAnchor(anchorIndex = 10, pageSize = 10, listLength = 25)
        val window = windowOf(state)
        assertEquals(10, window.first)
        assertEquals(19, window.last)
    }

    @Test
    fun `锚项在第 0 项定位首页`() {
        val state = FontListWindowPlanner.locateByAnchor(anchorIndex = 0, pageSize = 10, listLength = 25)
        val window = windowOf(state)
        assertEquals(0, window.first)
        assertEquals(9, window.last)
    }

    @Test
    fun `锚项在最末项定位末页`() {
        val state = FontListWindowPlanner.locateByAnchor(anchorIndex = 24, pageSize = 10, listLength = 25)
        val window = windowOf(state)
        assertEquals(20, window.first)
        assertEquals(24, window.last)
    }

    @Test
    fun `请求上界越界钳回末项并留痕`() {
        val state = FontListWindowPlanner.requestWindow(
            requestedFirst = 100,
            requestedLast = 105,
            pageSize = 10,
            listLength = 25,
        )
        val clamped = state as? FontListWindowState.Clamped ?: fail("期望 Clamped 态")
        assertEquals(100, clamped.requested.first)
        assertEquals(105, clamped.requested.last)
        assertEquals(20, clamped.window.first)
        assertEquals(24, clamped.window.last)
        assertEquals(ClampDirection.TO_LAST_ITEM, clamped.direction)
    }

    @Test
    fun `请求下界越界钳回首项并留痕`() {
        val state = FontListWindowPlanner.requestWindow(
            requestedFirst = -5,
            requestedLast = 3,
            pageSize = 10,
            listLength = 25,
        )
        val clamped = state as? FontListWindowState.Clamped ?: fail("期望 Clamped 态")
        assertEquals(-5, clamped.requested.first)
        assertEquals(3, clamped.requested.last)
        assertEquals(0, clamped.window.first)
        assertEquals(3, clamped.window.last)
        assertEquals(ClampDirection.TO_FIRST_ITEM, clamped.direction)
    }

    @Test
    fun `页大小为 0 拒绝`() {
        val rejected = rejectedOf(FontListWindowPlanner.openFirstPage(pageSize = 0, listLength = 25))
        assertEquals(FontListRejectReason.PAGE_SIZE_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `空列表返回空窗口不拒绝`() {
        val state = FontListWindowPlanner.openFirstPage(pageSize = 10, listLength = 0)
        val located = state as? FontListWindowState.Located ?: fail("期望 Located 空窗口")
        assertTrue(located.window.first > located.window.last)
        assertEquals(0, located.window.size)
        assertTrue(located.prefetch.isEmpty)
    }

    @Test
    fun `单元素列表窗口只含首项`() {
        val state = FontListWindowPlanner.locateByAnchor(anchorIndex = 0, pageSize = 10, listLength = 1)
        val window = windowOf(state)
        assertEquals(0, window.first)
        assertEquals(0, window.last)
        assertEquals(1, window.size)
    }

    @Test
    fun `预取区间额外回报相邻页且不越界`() {
        val state = FontListWindowPlanner.locateByAnchor(anchorIndex = 12, pageSize = 10, listLength = 45)
        val anchored = state as? FontListWindowState.Anchored ?: fail("期望 Anchored 态")
        assertEquals(10, anchored.window.first)
        assertEquals(19, anchored.window.last)
        assertEquals(0, anchored.prefetch.first)
        assertEquals(29, anchored.prefetch.last)
    }

    @Test
    fun `同输入两次规划结论逐字段一致幂等`() {
        val first = FontListWindowPlanner.locateByAnchor(anchorIndex = 12, pageSize = 10, listLength = 25)
        val second = FontListWindowPlanner.locateByAnchor(anchorIndex = 12, pageSize = 10, listLength = 25)
        assertEquals(first, second)
    }

    @Test
    fun `页大小正好整除末页满页`() {
        val state = FontListWindowPlanner.locateByAnchor(anchorIndex = 19, pageSize = 10, listLength = 20)
        val window = windowOf(state)
        assertEquals(10, window.first)
        assertEquals(19, window.last)
        assertEquals(10, window.size)
    }

    @Test
    fun `锚点越上界拒绝`() {
        val rejected = rejectedOf(
            FontListWindowPlanner.locateByAnchor(anchorIndex = 25, pageSize = 10, listLength = 25),
        )
        assertEquals(FontListRejectReason.ANCHOR_OUT_OF_RANGE, rejected.reason)
    }

    @Test
    fun `锚点为负拒绝`() {
        val rejected = rejectedOf(
            FontListWindowPlanner.locateByAnchor(anchorIndex = -1, pageSize = 10, listLength = 25),
        )
        assertEquals(FontListRejectReason.ANCHOR_OUT_OF_RANGE, rejected.reason)
    }

    @Test
    fun `相邻页向后再向前切换窗口跟随`() {
        val first = FontListWindowPlanner.openFirstPage(pageSize = 10, listLength = 25)
        val next = FontListWindowPlanner.requestWindow(10, 19, pageSize = 10, listLength = 25)
        val back = FontListWindowPlanner.requestWindow(0, 9, pageSize = 10, listLength = 25)
        assertEquals(0, windowOf(first).first)
        assertEquals(10, windowOf(next).first)
        assertEquals(0, windowOf(back).first)
    }

    @Test
    fun `大列表抽样锚项落在对应页`() {
        val state = FontListWindowPlanner.locateByAnchor(anchorIndex = 500, pageSize = 20, listLength = 1000)
        val window = windowOf(state)
        assertEquals(500, window.first)
        assertEquals(519, window.last)
        assertEquals(20, window.size)
    }

    @Test
    fun `列表长度为负拒绝`() {
        val rejected = rejectedOf(FontListWindowPlanner.openFirstPage(pageSize = 10, listLength = -1))
        assertEquals(FontListRejectReason.LIST_LENGTH_INVALID, rejected.reason)
    }

    @Test
    fun `页大小超上限拒绝`() {
        val rejected = rejectedOf(
            FontListWindowPlanner.openFirstPage(pageSize = FontListWindowSpec.PAGE_SIZE_MAX + 1, listLength = 25),
        )
        assertEquals(FontListRejectReason.PAGE_SIZE_OVER_MAX, rejected.reason)
    }

    @Test
    fun `预取区间包含主窗口且不缩窄主窗口`() {
        val state = FontListWindowPlanner.locateByAnchor(anchorIndex = 12, pageSize = 10, listLength = 45)
        val window = windowOf(state)
        val prefetch = when (state) {
            is FontListWindowState.Anchored -> state.prefetch
            else -> fail("期望 Anchored 态")
        }
        assertTrue(prefetch.first <= window.first)
        assertTrue(prefetch.last >= window.last)
        assertEquals(10, window.first)
        assertEquals(19, window.last)
    }

    @Test
    fun `拒绝态对后续事件粘滞不转出`() {
        val rejected = FontListWindowPlanner.openFirstPage(pageSize = 0, listLength = 25)
        val after = FontListWindowPlanner.apply(
            rejected,
            FontListWindowEvent.AnchorScrolled(anchorIndex = 3, pageSize = 10, listLength = 25),
        )
        assertTrue(after is FontListWindowState.Rejected)
        assertEquals(FontListRejectReason.PAGE_SIZE_NON_POSITIVE, (after as FontListWindowState.Rejected).reason)
    }

    @Test
    fun `零预取半径区间与主窗口重合`() {
        val state = FontListWindowPlanner.locateByAnchor(anchorIndex = 12, pageSize = 10, listLength = 45)
        val window = windowOf(state)
        val prefetch = FontListWindowPlanner.prefetchRange(window, prefetchBefore = 0, prefetchAfter = 0)
        assertEquals(window.first, prefetch.first)
        assertEquals(window.last, prefetch.last)
    }

    @Test
    fun `默认预取半径常量前后各扩一页`() {
        val state = FontListWindowPlanner.locateByAnchor(
            anchorIndex = 12,
            pageSize = 10,
            listLength = 45,
            prefetchBefore = FontListWindowSpec.PREFETCH_PAGES_BEFORE,
            prefetchAfter = FontListWindowSpec.PREFETCH_PAGES_AFTER,
        )
        val anchored = state as? FontListWindowState.Anchored ?: fail("期望 Anchored 态")
        assertEquals(0, anchored.prefetch.first)
        assertEquals(29, anchored.prefetch.last)
    }

    @Test
    fun `首页预取不越过列表下界`() {
        val state = FontListWindowPlanner.locateByAnchor(anchorIndex = 0, pageSize = 10, listLength = 45)
        val anchored = state as? FontListWindowState.Anchored ?: fail("期望 Anchored 态")
        assertEquals(0, anchored.prefetch.first)
        assertFalse(anchored.prefetch.first < 0)
    }
}
