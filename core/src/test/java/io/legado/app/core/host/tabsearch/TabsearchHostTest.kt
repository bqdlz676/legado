package io.legado.app.core.host.tabsearch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D25 搜索浮层单测：仅书架可展开、浮层高度、2/3 占满判据、文案键逐条钉死具体值。
 * 整数比较先判可视高非零；非法序号落 Failed 不夹紧；他 Tab 忽略展开态。
 */
class TabsearchHostTest {

    private fun host() = TabsearchHost()

    @Test
    fun `initial state is empty sentinel`() {
        val h = host()
        assertEquals(TabsearchStage.Empty, h.stage)
        assertFalse(h.state.canExpand)
        assertEquals(0, h.state.overlayHeight)
    }

    @Test
    fun `shelf collapsed keeps box height and not full`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(0, false, 56, 300, 1L))
        assertEquals(TabsearchStage.Ready, h.stage)
        assertTrue(h.state.canExpand)
        assertEquals(56, h.state.overlayHeight)
        assertFalse(h.state.full)
        assertEquals("tab.search.collapsed", h.state.copyKey)
        assertEquals(TabsearchMark.SHELF_COLLAPSED, h.lastMark)
    }

    @Test
    fun `shelf expanded fills viewport and marks full`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(0, true, 56, 300, 1L))
        assertEquals(300, h.state.overlayHeight)
        assertTrue(h.state.full)
        assertEquals("tab.search.expanded", h.state.copyKey)
        assertEquals(TabsearchMark.SHELF_EXPANDED, h.lastMark)
    }

    @Test
    fun `explore tab does not expose search entry`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(1, false, 56, 300, 1L))
        assertFalse(h.state.canExpand)
        assertEquals(0, h.state.overlayHeight)
        assertFalse(h.state.full)
        assertEquals("tab.search.unsupported", h.state.copyKey)
        assertEquals(TabsearchMark.OTHER_TAB, h.lastMark)
    }

    @Test
    fun `settings tab does not expose search entry`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(2, false, 56, 300, 1L))
        assertFalse(h.state.canExpand)
        assertEquals("tab.search.unsupported", h.state.copyKey)
    }

    @Test
    fun `negative current index fails`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(-1, false, 56, 300, 1L))
        assertEquals(TabsearchStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `current index three fails`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(3, false, 56, 300, 1L))
        assertEquals(TabsearchStage.Failed, h.stage)
        assertEquals(TabsearchMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative box height fails`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(0, false, -1, 300, 1L))
        assertEquals(TabsearchStage.Failed, h.stage)
    }

    @Test
    fun `negative visible height fails`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(0, false, 56, -4, 1L))
        assertEquals(TabsearchStage.Failed, h.stage)
    }

    @Test
    fun `zero viewport goes empty with empty copy key`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(0, false, 56, 0, 1L))
        assertEquals(TabsearchStage.Empty, h.stage)
        assertEquals(0, h.state.overlayHeight)
        assertFalse(h.state.full)
        assertEquals("tab.search.empty", h.state.copyKey)
        assertEquals(TabsearchMark.EMPTY_VIEWPORT, h.lastMark)
    }

    @Test
    fun `height exactly two thirds is not full`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(0, false, 200, 300, 1L))
        assertFalse(h.state.full)
    }

    @Test
    fun `height one above two thirds is full`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(0, false, 201, 300, 1L))
        assertTrue(h.state.full)
    }

    @Test
    fun `other tab ignores expanded flag`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(1, true, 56, 300, 1L))
        assertFalse(h.state.canExpand)
        assertEquals(0, h.state.overlayHeight)
        assertEquals("tab.search.unsupported", h.state.copyKey)
    }

    @Test
    fun `box taller than viewport degrades and clips to viewport`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(0, false, 320, 300, 1L))
        assertEquals(TabsearchStage.Degraded, h.stage)
        assertEquals(300, h.state.overlayHeight)
        assertEquals(TabsearchMark.BOX_TALL, h.lastMark)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(0, true, 56, 300, 1L))
        h.dispatch(TabsearchEvent.Reset)
        assertEquals(TabsearchStage.Empty, h.stage)
        assertEquals("", h.state.copyKey)
    }

    @Test
    fun `half height is not full`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(0, false, 150, 300, 1L))
        assertFalse(h.state.full)
    }

    @Test
    fun `tall collapsed box above two thirds is full`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(0, false, 250, 300, 1L))
        assertTrue(h.state.full)
    }

    @Test
    fun `invalid decision keeps overlay height zero`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(9, true, 250, 300, 1L))
        assertEquals(0, h.state.overlayHeight)
        assertFalse(h.state.full)
    }

    @Test
    fun `stats tally shelf other tab and expanded`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(0, false, 56, 300, 1L))
        h.dispatch(TabsearchEvent.Inspect(0, true, 56, 300, 1L))
        h.dispatch(TabsearchEvent.Inspect(2, false, 56, 300, 1L))
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.shelfCount)
        assertEquals(1, h.stats.expandedCount)
        assertEquals(1, h.stats.otherTabCount)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(TabsearchEvent.Inspect(0, true, 56, 300, 1L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["expandedCount"])
        assertTrue(TabsearchStats.Empty.snapshot().values.all { it == 0 })
    }
}
