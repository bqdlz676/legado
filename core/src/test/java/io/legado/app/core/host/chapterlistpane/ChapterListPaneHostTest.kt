package io.legado.app.core.host.chapterlistpane

import io.legado.app.core.host.chapterlistpane.ChapterListPaneHost
import io.legado.app.core.host.chapterlistpane.ChapterMark
import io.legado.app.core.host.chapterlistpane.ChapterRow
import io.legado.app.core.host.chapterlistpane.PaneEvent
import io.legado.app.core.host.chapterlistpane.PaneMark
import io.legado.app.core.host.chapterlistpane.PaneStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节列表面板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ChapterListPaneHostTest {

    private fun host() = ChapterListPaneHost()

    private fun sampleRows(): List<ChapterRow> = listOf(
        ChapterRow(index = 0, title = "第一章", mark = ChapterMark.NONE),
        ChapterRow(index = 1, title = "第二章", mark = ChapterMark.NONE),
        ChapterRow(index = 2, title = "第三章", mark = ChapterMark.NONE),
    )

    @Test
    fun `initial state is empty`() {
        val h = host()
        assertEquals(PaneStage.Empty, h.stage)
        assertEquals(-1, h.state.current)
        assertTrue(h.state.rows.isEmpty())
    }

    @Test
    fun `data ready enters ready with rows`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        assertEquals(PaneStage.Ready, h.stage)
        assertEquals(3, h.state.rows.size)
    }

    @Test
    fun `jump in range updates current index`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.Jump(index = 1))
        assertEquals(1, h.state.current)
    }

    @Test
    fun `jump below zero is rejected and current untouched`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.Jump(index = 1))
        h.dispatch(PaneEvent.Jump(index = -1))
        assertEquals(1, h.state.current)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PaneMark.REJECTED, h.lastMark)
    }

    @Test
    fun `jump above size is rejected and current untouched`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.Jump(index = 0))
        h.dispatch(PaneEvent.Jump(index = 3))
        assertEquals(0, h.state.current)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `mark read sets row mark to read`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.MarkRead(index = 0))
        assertEquals(ChapterMark.READ, h.state.rows[0].mark)
    }

    @Test
    fun `mark read on current row keeps current mark and counts priority`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.Jump(index = 2))
        h.dispatch(PaneEvent.MarkRead(index = 2))
        assertEquals(ChapterMark.CURRENT, h.displayRows()[2].mark)
        assertEquals(1, h.stats.priorityCount)
        assertEquals(PaneMark.PRIORITY, h.lastMark)
    }

    @Test
    fun `repeated mark read is idempotent`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.MarkRead(index = 0))
        h.dispatch(PaneEvent.MarkRead(index = 0))
        assertEquals(1, h.stats.repeatedCount)
        assertEquals(PaneMark.IDENTICAL, h.lastMark)
    }

    @Test
    fun `reversed only flips display order and keeps source index`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.SetReversed(on = true))
        assertTrue(h.state.reversed)
        assertEquals(2, h.displayRows()[0].index)
        assertEquals(0, h.displayRows()[2].index)
        assertEquals(0, h.state.rows[0].index)
    }

    @Test
    fun `empty data ready list enters empty stage`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(emptyList()))
        assertEquals(PaneStage.Empty, h.stage)
    }

    @Test
    fun `data missing after data ready enters failed and retains rows`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.DataMissing(reason = "network"))
        assertEquals(PaneStage.Failed, h.stage)
        assertEquals(3, h.state.rows.size)
    }

    @Test
    fun `data ready after missing clears failed`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.DataMissing(reason = "network"))
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        assertEquals(PaneStage.Ready, h.stage)
        assertFalse(h.state.rows.isEmpty())
    }

    @Test
    fun `mark read out of bounds is rejected`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.MarkRead(index = 9))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PaneMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset restores empty snapshot while stats are retained`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.Jump(index = 1))
        h.dispatch(PaneEvent.Reset)
        assertEquals(PaneStage.Empty, h.stage)
        assertEquals(-1, h.state.current)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `set reversed false keeps source order`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.SetReversed(on = false))
        assertEquals(0, h.displayRows()[0].index)
        assertEquals(2, h.displayRows()[2].index)
    }

    @Test
    fun `snapshot exposes event rejected repeated priority counters`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.Jump(index = 1))
        h.dispatch(PaneEvent.Jump(index = -1))
        h.dispatch(PaneEvent.MarkRead(index = 0))
        h.dispatch(PaneEvent.MarkRead(index = 0))
        val snap = h.stats.snapshot()
        assertEquals(5, snap["eventTotal"])
        assertEquals(1, snap["rejectedCount"])
        assertEquals(1, snap["repeatedCount"])
        assertEquals(0, snap["priorityCount"])
    }

    @Test
    fun `reset retains rejected and repeated counters`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.Jump(index = -1))
        h.dispatch(PaneEvent.Reset)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PaneStage.Empty, h.stage)
        assertEquals(-1, h.state.current)
    }

    @Test
    fun `failed stage retains current selection`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.Jump(index = 2))
        h.dispatch(PaneEvent.DataMissing(reason = "network"))
        assertEquals(2, h.state.current)
        assertEquals(3, h.state.rows.size)
    }

    @Test
    fun `degraded latch survives later valid jump`() {
        val h = host()
        h.dispatch(PaneEvent.DataReady(sampleRows()))
        h.dispatch(PaneEvent.Jump(index = -1))
        h.dispatch(PaneEvent.Jump(index = 1))
        assertEquals(PaneStage.Degraded, h.stage)
    }

    @Test
    fun `empty stats baseline all zero`() {
        val snap = ChapterListPaneStats.Empty.snapshot()
        assertTrue(snap.values.all { it == 0 })
    }
}
