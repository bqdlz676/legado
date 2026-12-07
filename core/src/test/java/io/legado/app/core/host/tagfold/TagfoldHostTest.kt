package io.legado.app.core.host.tagfold

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折角规格单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TagfoldHostTest {

    @Test
    fun `fresh host starts empty with zero snapshot`() {
        val h = TagfoldHost()
        assertEquals(FoldStage.Empty, h.stage)
        assertEquals(0, h.state.stripWidth)
        assertEquals(0, h.state.shelfHeight)
        assertEquals(0, h.state.cornerW)
        assertEquals(0, h.state.folds)
        assertEquals(0, h.state.visibleH)
        assertFalse(h.state.doubleFold)
    }

    @Test
    fun `narrow strip needs no fold and stays ready`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(30, 100, 1000L))
        assertEquals(FoldStage.Ready, h.stage)
        assertEquals(0, h.state.folds)
        assertEquals(30, h.state.visibleH)
        assertEquals(7, h.state.cornerW)
        assertFalse(h.state.doubleFold)
    }

    @Test
    fun `corner width divides strip width by four`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(40, 100, 1000L))
        assertEquals(10, h.state.cornerW)
    }

    @Test
    fun `corner width keeps the division remainder`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(45, 100, 1000L))
        assertEquals(11, h.state.cornerW)
    }

    @Test
    fun `one fold halves the visible height`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(150, 100, 1000L))
        assertEquals(1, h.state.folds)
        assertEquals(75, h.state.visibleH)
        assertFalse(h.state.doubleFold)
        assertEquals(FoldMark.ONCE, h.lastMark)
        assertEquals(1, h.stats.onceCount)
    }

    @Test
    fun `two folds divide visible height by three`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(301, 100, 1000L))
        assertEquals(2, h.state.folds)
        assertEquals(100, h.state.visibleH)
        assertTrue(h.state.doubleFold)
        assertEquals(FoldMark.DOUBLE, h.lastMark)
        assertEquals(1, h.stats.doubleCount)
    }

    @Test
    fun `boundary width equals shelf needs no fold`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(100, 100, 1000L))
        assertEquals(0, h.state.folds)
        assertEquals(100, h.state.visibleH)
        assertEquals(FoldStage.Ready, h.stage)
    }

    @Test
    fun `boundary twice shelf folds once`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(200, 100, 1000L))
        assertEquals(1, h.state.folds)
        assertEquals(100, h.state.visibleH)
    }

    @Test
    fun `above twice shelf folds twice`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(201, 100, 1000L))
        assertEquals(2, h.state.folds)
        assertTrue(h.state.doubleFold)
    }

    @Test
    fun `zero shelf height enters failed`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(50, 0, 1000L))
        assertEquals(FoldStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(FoldMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative shelf height enters failed`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(50, -3, 1000L))
        assertEquals(FoldStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative strip width enters failed`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(-10, 100, 1000L))
        assertEquals(FoldStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `zero width lands empty`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(0, 100, 1000L))
        assertEquals(FoldStage.Empty, h.stage)
        assertEquals(0, h.state.folds)
        assertEquals(0, h.state.visibleH)
    }

    @Test
    fun `repeated same spec is idempotent`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(150, 100, 1000L))
        h.dispatch(FoldEvent.SetFold(150, 100, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(FoldMark.IDEMPOTENT, h.lastMark)
        assertEquals(75, h.state.visibleH)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(150, 100, 1000L))
        h.dispatch(FoldEvent.Reset)
        assertEquals(FoldStage.Empty, h.stage)
        assertEquals(0, h.state.stripWidth)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(FoldMark.RESET, h.lastMark)
    }

    @Test
    fun `failed later events are rejected`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(50, 0, 1000L))
        h.dispatch(FoldEvent.SetFold(50, 100, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FoldMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = TagfoldHost()
        h.dispatch(FoldEvent.SetFold(150, 100, 1000L))
        h.dispatch(FoldEvent.SetFold(301, 100, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["onceCount"])
        assertEquals(1, snap["doubleCount"])
        val emptySnap = TagfoldStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
