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

    @Test
    fun `等边界合法零高超宽优先越界负高失败驳回保留前态`() {
        val equal = FoldblankHost()
        equal.dispatch(FoldblankEvent.Evaluate(300, 400, 300, 300, 400, 1L))
        assertEquals(BlankKind.NONE, equal.state.kind)
        assertEquals(FoldblankStage.Ready, equal.stage)

        val zeroH = FoldblankHost()
        zeroH.dispatch(FoldblankEvent.Evaluate(300, 0, 40, 20, 20, 1L))
        assertEquals(BlankKind.NO_PAGE_WIDE, zeroH.state.kind)

        val negH = FoldblankHost()
        negH.dispatch(FoldblankEvent.Evaluate(300, -1, 40, 20, 20, 1L))
        assertEquals(FoldblankStage.Failed, negH.stage)

        val overFirst = FoldblankHost()
        overFirst.dispatch(FoldblankEvent.Evaluate(300, 400, 500, 999, 20, 1L))
        assertEquals(BlankKind.FOLD_OVERSIZE, overFirst.state.kind)

        val afterFail = FoldblankHost()
        afterFail.dispatch(FoldblankEvent.Evaluate(-1, 400, 40, 20, 20, 1L))
        val keptReason = afterFail.reason
        afterFail.dispatch(FoldblankEvent.Evaluate(300, 400, 40, 20, 20, 2L))
        assertEquals(FoldblankStage.Failed, afterFail.stage)
        assertEquals(2, afterFail.stats.failedCount)
        assertEquals(keptReason, afterFail.reason)
    }

    @Test
    fun `综合批次分桶计数复位保留统计与时刻回带`() {
        val h = FoldblankHost()
        h.dispatch(FoldblankEvent.Evaluate(300, 400, 40, 20, 20, 1000L))
        h.dispatch(FoldblankEvent.Evaluate(0, 400, 40, 20, 20, 1001L))
        h.dispatch(FoldblankEvent.Evaluate(300, 400, 320, 20, 20, 1002L))
        h.dispatch(FoldblankEvent.Evaluate(300, 400, 40, 301, 20, 1003L))
        h.dispatch(FoldblankEvent.Evaluate(-1, 400, 40, 20, 20, 1004L))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(3, s.blankCount)
        assertEquals(1, s.noPageCount)
        assertEquals(1, s.oversizeCount)
        assertEquals(1, s.oobCount)
        assertEquals(1, s.successCount)
        assertEquals(1, s.failedCount)
        // pageW=-1 非法走 fail 提前返回（Host.kt:62-65），不更新 lastSeenMs；末次合法打点=1003
        assertEquals(1003L, s.lastSeenMs)

        h.dispatch(FoldblankEvent.Reset)
        assertEquals(5, h.stats.eventTotal)
        assertEquals(3, h.stats.blankCount)
        assertEquals(FoldblankStage.Ready, h.stage)
    }
}
