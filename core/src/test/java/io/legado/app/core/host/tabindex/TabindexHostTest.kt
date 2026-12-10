package io.legado.app.core.host.tabindex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页签排布状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 全程整数几何：间距 8、最小高度 36，位置与高度直接钉死在断言里。
 */
class TabindexHostTest {

    private fun host() = TabindexHost()

    @Test
    fun `initial state is empty sentinel with no slots`() {
        val h = host()
        assertEquals(TabindexStage.Empty, h.stage)
        assertEquals(0, h.state.count)
        assertEquals(0, h.state.slots.size)
        assertFalse(h.state.compressed)
        assertFalse(h.state.overflow)
    }

    @Test
    fun `three tabs in three hundred height lay out normally`() {
        val h = host()
        h.dispatch(TabindexEvent.Layout(3, 300, 1L))
        assertEquals(TabindexStage.Ready, h.stage)
        assertFalse(h.state.compressed)
        assertFalse(h.state.overflow)
        assertEquals(3, h.state.slots.size)
        val first = h.state.slots[0]
        assertEquals(0, first.top)
        assertEquals(94, first.height)
        assertEquals(8, first.gap)
    }

    @Test
    fun `slot one top equals height plus gap`() {
        val h = host()
        h.dispatch(TabindexEvent.Layout(3, 300, 1L))
        val second = h.state.slots[1]
        assertEquals(102, second.top)
        assertEquals(94, second.height)
    }

    @Test
    fun `slot two top accumulates two strides`() {
        val h = host()
        h.dispatch(TabindexEvent.Layout(3, 300, 1L))
        val third = h.state.slots[2]
        assertEquals(204, third.top)
        assertEquals(94, third.height)
    }

    @Test
    fun `single tab takes full page height`() {
        val h = host()
        h.dispatch(TabindexEvent.Layout(1, 120, 1L))
        assertEquals(TabindexStage.Ready, h.stage)
        assertEquals(120, h.state.slots[0].height)
        assertEquals(0, h.state.slots[0].top)
    }

    @Test
    fun `many tabs below min height compress and overflow`() {
        val h = host()
        h.dispatch(TabindexEvent.Layout(10, 300, 1L))
        assertTrue(h.state.compressed)
        assertTrue(h.state.overflow)
        assertEquals(36, h.state.slots[0].height)
        assertEquals(TabindexStage.Degraded, h.stage)
        assertEquals(TabindexMark.OVERFLOW, h.lastMark)
        assertEquals(1, h.stats.overflowCount)
        assertEquals(1, h.stats.compressedCount)
    }

    @Test
    fun `zero count lands empty with empty slot list`() {
        val h = host()
        h.dispatch(TabindexEvent.Layout(0, 300, 1L))
        assertEquals(TabindexStage.Empty, h.stage)
        assertEquals(0, h.state.slots.size)
        assertEquals("", h.reason)
    }

    @Test
    fun `negative count fails with reason`() {
        val h = host()
        h.dispatch(TabindexEvent.Layout(-1, 300, 1L))
        assertEquals(TabindexStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero page height fails`() {
        val h = host()
        h.dispatch(TabindexEvent.Layout(3, 0, 1L))
        assertEquals(TabindexStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `count above max fails`() {
        val h = host()
        h.dispatch(TabindexEvent.Layout(1001, 300, 1L))
        assertEquals(TabindexStage.Failed, h.stage)
        assertEquals(TabindexMark.INVALID, h.lastMark)
    }

    @Test
    fun `failed stage rejects later layout events`() {
        val h = host()
        h.dispatch(TabindexEvent.Layout(-1, 300, 1L))
        h.dispatch(TabindexEvent.Layout(3, 300, 1L))
        assertEquals(TabindexStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = host()
        h.dispatch(TabindexEvent.Layout(3, 300, 1L))
        h.dispatch(TabindexEvent.Reset)
        assertEquals(TabindexStage.Empty, h.stage)
        assertEquals(0, h.state.slots.size)
        assertEquals(0, h.state.count)
    }

    @Test
    fun `slot indices run from zero to count minus one`() {
        val h = host()
        h.dispatch(TabindexEvent.Layout(4, 400, 1L))
        assertEquals(0, h.state.slots[0].index)
        assertEquals(3, h.state.slots[3].index)
        assertEquals(4, h.state.slots.size)
    }

    @Test
    fun `every slot carries the fixed eight pixel gap`() {
        val h = host()
        h.dispatch(TabindexEvent.Layout(4, 400, 1L))
        assertTrue(h.state.slots.all { it.gap == 8 })
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(TabindexEvent.Layout(3, 300, 1L))
        h.dispatch(TabindexEvent.Layout(10, 300, 1L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["overflowCount"])
        val emptySnap = TabindexStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
