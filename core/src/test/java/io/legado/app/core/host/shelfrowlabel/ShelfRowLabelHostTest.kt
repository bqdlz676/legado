package io.legado.app.core.host.shelfrowlabel

import io.legado.app.core.host.shelfrowlabel.LabelMark
import io.legado.app.core.host.shelfrowlabel.LabelStage
import io.legado.app.core.host.shelfrowlabel.RowLabel
import io.legado.app.core.host.shelfrowlabel.ShelfRowLabelEvent
import io.legado.app.core.host.shelfrowlabel.ShelfRowLabelHost
import io.legado.app.core.host.shelfrowlabel.ShelfRowLabelStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架行标状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfRowLabelHostTest {

    private fun host() = ShelfRowLabelHost()

    @Test
    fun `initial state empty with default visible rows`() {
        val h = host()
        assertEquals(0, h.state.labels.size)
        assertEquals(10, h.state.visibleRows)
        assertEquals(LabelStage.Empty, h.stage)
    }

    @Test
    fun `data ready labels sorted ascending`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.DataReady(
            listOf(
                RowLabel(row = 2, text = "B", collapsed = false),
                RowLabel(row = 0, text = "A", collapsed = false),
                RowLabel(row = 1, text = "C", collapsed = true),
            ),
        ))
        assertEquals(listOf(0, 1, 2), h.state.labels.map { it.row })
        assertEquals(LabelStage.Ready, h.stage)
    }

    @Test
    fun `negative row dropped`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.DataReady(
            listOf(
                RowLabel(row = -1, text = "X", collapsed = false),
                RowLabel(row = 1, text = "Y", collapsed = false),
            ),
        ))
        assertEquals(1, h.state.labels.size)
        assertEquals(1, h.stats.droppedCount)
        assertEquals(LabelMark.DROPPED, h.lastMark)
    }

    @Test
    fun `duplicate row keeps first`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.DataReady(
            listOf(
                RowLabel(row = 1, text = "first", collapsed = false),
                RowLabel(row = 1, text = "second", collapsed = true),
            ),
        ))
        assertEquals(1, h.state.labels.size)
        assertEquals("first", h.state.labels.first().text)
        assertFalse(h.state.labels.first().collapsed)
        assertEquals(1, h.stats.dedupedCount)
    }

    @Test
    fun `blank text filled with fallback`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.DataReady(
            listOf(RowLabel(row = 1, text = "   ", collapsed = false)),
        ))
        assertEquals(ShelfRowLabelHost.FALLBACK_TEXT, h.state.labels.first().text)
        assertEquals(1, h.stats.filledCount)
        assertEquals(LabelMark.FILLED, h.lastMark)
    }

    @Test
    fun `row zero forced open even when input collapsed`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.DataReady(
            listOf(
                RowLabel(row = 0, text = "A", collapsed = true),
                RowLabel(row = 1, text = "B", collapsed = false),
            ),
        ))
        assertFalse(h.state.labels.first().collapsed)
        assertEquals(1, h.stats.forcedOpenCount)
        assertEquals(LabelMark.FORCED_OPEN, h.lastMark)
        assertEquals(LabelStage.Degraded, h.stage)
    }

    @Test
    fun `toggle existing row flips collapsed`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.DataReady(listOf(RowLabel(row = 1, text = "B", collapsed = false))))
        h.dispatch(ShelfRowLabelEvent.Toggle(row = 1))
        assertTrue(h.state.labels.first { it.row == 1 }.collapsed)
        h.dispatch(ShelfRowLabelEvent.Toggle(row = 1))
        assertFalse(h.state.labels.first { it.row == 1 }.collapsed)
    }

    @Test
    fun `toggle unknown row rejected`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.DataReady(listOf(RowLabel(row = 1, text = "B", collapsed = false))))
        h.dispatch(ShelfRowLabelEvent.Toggle(row = 99))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(LabelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `toggle row zero cannot collapse`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.DataReady(
            listOf(
                RowLabel(row = 0, text = "A", collapsed = false),
                RowLabel(row = 1, text = "B", collapsed = false),
            ),
        ))
        h.dispatch(ShelfRowLabelEvent.Toggle(row = 0))
        assertFalse(h.state.labels.first { it.row == 0 }.collapsed)
        assertEquals(LabelMark.FORCED_OPEN, h.lastMark)
    }

    @Test
    fun `set visible rows within range sets`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.SetVisibleRows(n = 12))
        assertEquals(12, h.state.visibleRows)
        assertEquals(LabelMark.PLAIN, h.lastMark)
    }

    @Test
    fun `visible rows above max clamped`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.DataReady(listOf(RowLabel(row = 0, text = "A", collapsed = false))))
        h.dispatch(ShelfRowLabelEvent.SetVisibleRows(n = 300))
        assertEquals(200, h.state.visibleRows)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(LabelMark.CLAMPED, h.lastMark)
        // labels 非空且 clamped 置 degradedSeen，落 Degraded（Empty 仅在无标签时优先）。
        assertEquals(LabelStage.Degraded, h.stage)
    }

    @Test
    fun `visible rows below min clamped`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.SetVisibleRows(n = 0))
        assertEquals(1, h.state.visibleRows)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `data ready empty list stays empty`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.DataReady(emptyList()))
        assertEquals(0, h.state.labels.size)
        assertEquals(LabelStage.Empty, h.stage)
    }

    @Test
    fun `reset restores empty`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.DataReady(listOf(RowLabel(row = 1, text = "B", collapsed = false))))
        h.dispatch(ShelfRowLabelEvent.SetVisibleRows(n = 15))
        h.dispatch(ShelfRowLabelEvent.Reset)
        assertEquals(0, h.state.labels.size)
        assertEquals(10, h.state.visibleRows)
        assertEquals(LabelStage.Empty, h.stage)
    }

    @Test
    fun `mixed batch degrades with all counts`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.DataReady(
            listOf(
                RowLabel(row = -2, text = "X", collapsed = false),
                RowLabel(row = 1, text = "first", collapsed = false),
                RowLabel(row = 1, text = "second", collapsed = true),
                RowLabel(row = 2, text = "", collapsed = false),
                RowLabel(row = 0, text = "A", collapsed = true),
            ),
        ))
        assertEquals(1, h.stats.droppedCount)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(1, h.stats.filledCount)
        assertEquals(1, h.stats.forcedOpenCount)
        assertEquals(LabelStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot and empty stats`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.DataReady(listOf(RowLabel(row = 1, text = "B", collapsed = false))))
        val snap = h.stats.snapshot()
        assertEquals(7, snap.size)
        assertEquals(1, snap["eventTotal"])
        val empty = ShelfRowLabelStats.Empty
        assertEquals(0, empty.eventTotal)
        assertTrue(empty.snapshot().values.all { it == 0 })
    }

    // 主路径：可见行数等于下限 1 不钳制，回读 1，标记 PLAIN，不计 clamped。
    @Test
    fun `visible rows equal lower bound clamps neither`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.SetVisibleRows(n = 1))
        assertEquals(1, h.state.visibleRows)
        assertEquals(LabelMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：可见行数等于上限 200 不钳制，回读 200，不计 clamped。
    @Test
    fun `visible rows equal upper bound clamps neither`() {
        val h = host()
        h.dispatch(ShelfRowLabelEvent.SetVisibleRows(n = 200))
        assertEquals(200, h.state.visibleRows)
        assertEquals(0, h.stats.clampedCount)
    }
}
