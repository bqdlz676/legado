package io.legado.app.core.host.foldblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折角空态单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FoldblankHostTest {

    @Test
    fun `fresh host starts ready with none entry`() {
        val h = FoldblankHost()
        assertEquals(FoldblankStage.Ready, h.stage)
        assertFalse(h.state.active)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals("", h.state.entry.textKey)
    }

    @Test
    fun `zero page width lands no page blank`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(0, 400, 40, 20, 20, 1000L))
        assertEquals(BlankKind.NO_PAGE_WIDE, h.state.kind)
        assertEquals("fold.blank.no_page", h.state.entry.textKey)
        assertEquals(FoldblankStage.Empty, h.stage)
        assertTrue(h.state.active)
    }

    @Test
    fun `negative page width enters failed`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(-1, 400, 40, 20, 20, 1000L))
        assertEquals(FoldblankStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(FoldblankMark.INVALID, h.lastMark)
    }

    @Test
    fun `side wider than page lands oversize blank`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(300, 400, 320, 20, 20, 1000L))
        assertEquals(BlankKind.FOLD_OVERSIZE, h.state.kind)
        assertEquals("fold.blank.oversize", h.state.entry.textKey)
        assertEquals(FoldblankStage.Degraded, h.stage)
        assertEquals(1, h.stats.oversizeCount)
    }

    @Test
    fun `side taller than page lands oversize blank`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(300, 400, 410, 20, 20, 1000L))
        assertEquals(BlankKind.FOLD_OVERSIZE, h.state.kind)
        assertEquals("fold.blank.oversize", h.state.entry.textKey)
        assertEquals(1, h.stats.oversizeCount)
    }

    @Test
    fun `vertex past page width lands oob blank`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(300, 400, 40, 301, 20, 1000L))
        assertEquals(BlankKind.VERTEX_OOB, h.state.kind)
        assertEquals("fold.blank.vertex_oob", h.state.entry.textKey)
        assertEquals(FoldblankStage.Empty, h.stage)
        assertEquals(1, h.stats.oobCount)
    }

    @Test
    fun `vertex past page height lands oob blank`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(300, 400, 40, 20, 401, 1000L))
        assertEquals(BlankKind.VERTEX_OOB, h.state.kind)
        assertEquals(1, h.stats.oobCount)
    }

    @Test
    fun `negative vertex coordinate lands oob blank`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(300, 400, 40, -1, 20, 1000L))
        assertEquals(BlankKind.VERTEX_OOB, h.state.kind)
        assertEquals(1, h.stats.oobCount)
    }

    @Test
    fun `normal input yields none and counts success`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(300, 400, 40, 20, 20, 1000L))
        assertEquals(BlankKind.NONE, h.state.kind)
        assertFalse(h.state.active)
        assertEquals(FoldblankStage.Ready, h.stage)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `no page takes priority over oversize`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(0, 400, 500, 20, 20, 1000L))
        assertEquals(BlankKind.NO_PAGE_WIDE, h.state.kind)
        assertEquals(0, h.stats.oversizeCount)
        assertEquals(1, h.stats.noPageCount)
    }

    @Test
    fun `negative side enters failed`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(300, 400, -4, 20, 20, 1000L))
        assertEquals(FoldblankStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `blank hit sets blank mark`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(300, 400, 320, 20, 20, 1000L))
        assertEquals(FoldblankMark.BLANK, h.lastMark)
        assertEquals(1, h.stats.blankCount)
    }

    @Test
    fun `reset returns to ready none`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(300, 400, 320, 20, 20, 1000L))
        h.dispatch(FoldblankEvent.Reset)
        assertEquals(FoldblankStage.Ready, h.stage)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertFalse(h.state.active)
        assertEquals(FoldblankMark.RESET, h.lastMark)
    }

    @Test
    fun `no page suggestion and hint are concrete`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(0, 400, 40, 20, 20, 1000L))
        assertEquals("页面尚未排版完成，请稍候再拖动折角", h.state.entry.suggestion)
        assertEquals("pageW=0", h.state.entry.hint)
    }

    @Test
    fun `oob hint carries vertex coordinates`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(300, 400, 40, 301, 20, 1000L))
        assertTrue(h.state.entry.hint.contains("301"))
        assertTrue(h.state.entry.hint.contains("20"))
    }

    @Test
    fun `snapshot counters and empty baseline all zero`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(0, 400, 40, 20, 20, 1000L))
        h.dispatch(FoldblankEvent.Evaluate(300, 400, 40, 20, 20, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["blankCount"])
        assertEquals(1, snap["noPageCount"])
        assertEquals(1, snap["successCount"])
        val emptySnap = FoldblankStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
