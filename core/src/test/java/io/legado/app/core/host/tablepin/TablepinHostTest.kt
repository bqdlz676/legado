package io.legado.app.core.host.tablepin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** tablepin 表头吸附纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class TablepinHostTest {

    @Test
    fun `no scroll keeps header free and all visible`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(0, 0, listOf(100, 100), 0, 1000L))
        assertFalse(h.state.headerPinned)
        assertEquals(0, h.state.headerOffsetY)
        assertTrue(h.state.slippedColumns.isEmpty())
        assertTrue(h.state.columns.all { it.visible })
        assertEquals(TablepinStage.Ready, h.stage)
    }

    @Test
    fun `positive vertical scroll pins header`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(120, 0, listOf(100, 100), 0, 1000L))
        assertTrue(h.state.headerPinned)
        assertEquals(120, h.state.headerOffsetY)
        assertEquals(1, h.stats.pinnedCount)
    }

    @Test
    fun `horizontal slide pushes first column out`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(0, 100, listOf(100, 100), 0, 1000L))
        assertEquals(listOf(0), h.state.slippedColumns)
        assertFalse(h.state.columns[0].visible)
        assertTrue(h.state.columns[1].visible)
        assertEquals(0, h.state.columns[1].offsetX)
    }

    @Test
    fun `frozen column never slips`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(0, 100, listOf(100, 100), 1, 1000L))
        assertTrue(h.state.slippedColumns.isEmpty())
        assertTrue(h.state.columns[0].visible)
        assertEquals(listOf(0), h.state.frozenColumns)
    }

    @Test
    fun `partial overlap stays visible`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(0, 50, listOf(100, 100), 0, 1000L))
        assertTrue(h.state.slippedColumns.isEmpty())
        assertEquals(-50, h.state.columns[0].offsetX)
        assertTrue(h.state.columns[0].visible)
    }

    @Test
    fun `cumulative widths track slipped middle`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(0, 90, listOf(60, 60, 60), 0, 1000L))
        assertEquals(listOf(0), h.state.slippedColumns)
        assertEquals(-30, h.state.columns[1].offsetX)
        assertTrue(h.state.columns[1].visible)
        assertEquals(30, h.state.columns[2].offsetX)
    }

    @Test
    fun `empty widths land empty`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(0, 0, emptyList(), 0, 1000L))
        assertEquals(TablepinStage.Empty, h.stage)
        assertTrue(h.state.columns.isEmpty())
    }

    @Test
    fun `negative width fails`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(0, 0, listOf(-10), 0, 1000L))
        assertEquals(TablepinStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `frozen count above size fails`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(0, 0, listOf(100), 2, 1000L))
        assertEquals(TablepinStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative offset clamps to zero and degrades`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(-5, -3, listOf(100), 0, 1000L))
        assertEquals(0, h.state.headerOffsetY)
        assertEquals(TablepinStage.Degraded, h.stage)
        assertEquals(TablepinMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(120, 90, listOf(60, 60), 0, 1000L))
        h.dispatch(TablepinEvent.Reset)
        assertEquals(TablepinStage.Empty, h.stage)
        assertTrue(h.state.columns.isEmpty())
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `rejected after failed stage keeps counting rejections`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(0, 0, listOf(-10), 0, 1000L))
        h.dispatch(TablepinEvent.Scroll(0, 0, listOf(100), 0, 1000L))
        assertEquals(TablepinStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(TablepinMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot records pinned slipped clamped counters`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(120, 100, listOf(100, 100), 0, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["pinnedCount"])
        assertEquals(1, snap["slippedCount"])
        assertTrue(TablepinStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `reset retains accumulated pinned slipped success counters`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(120, 100, listOf(100, 100), 0, 1000L))
        h.dispatch(TablepinEvent.Reset)
        assertEquals(TablepinStage.Empty, h.stage)
        assertEquals(1, h.stats.eventTotal)
        assertEquals(1, h.stats.pinnedCount)
        assertEquals(1, h.stats.slippedCount)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `failed stage rejected scroll does not grow success`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(0, 0, listOf(-10), 0, 1000L))
        h.dispatch(TablepinEvent.Scroll(0, 0, listOf(100), 0, 1000L))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `empty widths counts success without pinned slipped`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(0, 0, emptyList(), 0, 1000L))
        assertEquals(1, h.stats.successCount)
        assertEquals(0, h.stats.pinnedCount)
        assertEquals(0, h.stats.slippedCount)
    }

    @Test
    fun `mixed batch tally matches scrolls`() {
        val h = TablepinHost()
        h.dispatch(TablepinEvent.Scroll(120, 100, listOf(100, 100), 0, 1000L))
        h.dispatch(TablepinEvent.Scroll(0, 0, listOf(100, 100), 0, 2000L))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.pinnedCount)
        assertEquals(1, h.stats.slippedCount)
        assertEquals(2, h.stats.successCount)
    }
}
