package io.legado.app.core.host.detailfold

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 段落折叠单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DetailfoldHostTest {

    @Test
    fun `fresh host is empty with zero visible folded and default threshold`() {
        val h = DetailfoldHost()
        assertEquals(DetailfoldStage.Empty, h.stage)
        assertEquals(0, h.state.total)
        assertEquals(0, h.state.visible)
        assertEquals(0, h.state.folded)
        assertEquals(20, h.state.expandThreshold)
    }

    @Test
    fun `paragraphs over budget split into visible and folded`() {
        val h = DetailfoldHost()
        h.dispatch(DetailfoldEvent.SetParagraphs(total = 30, budget = 10))
        assertEquals(DetailfoldStage.Ready, h.stage)
        assertEquals(10, h.state.visible)
        assertEquals(20, h.state.folded)
        assertEquals(10, h.state.expandThreshold)
    }

    @Test
    fun `paragraphs under budget keep all visible with zero folded`() {
        val h = DetailfoldHost()
        h.dispatch(DetailfoldEvent.SetParagraphs(total = 5, budget = 20))
        assertEquals(5, h.state.visible)
        assertEquals(0, h.state.folded)
    }

    @Test
    fun `out of range budget is clamped and degrades stage`() {
        val h = DetailfoldHost()
        h.dispatch(DetailfoldEvent.SetParagraphs(total = 30, budget = 0))
        assertEquals(1, h.state.budget)
        h.dispatch(DetailfoldEvent.SetParagraphs(total = 30, budget = 999))
        assertEquals(200, h.state.budget)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(DetailfoldStage.Degraded, h.stage)
    }

    @Test
    fun `expand reveals every paragraph and clears folded`() {
        val h = DetailfoldHost()
        h.dispatch(DetailfoldEvent.SetParagraphs(total = 30, budget = 10))
        h.dispatch(DetailfoldEvent.Expand)
        assertEquals(30, h.state.visible)
        assertEquals(0, h.state.folded)
        assertEquals(DetailfoldMark.EXPANDED, h.lastMark)
        assertEquals(1, h.stats.expandedCount)
    }

    @Test
    fun `expand on empty document is rejected`() {
        val h = DetailfoldHost()
        h.dispatch(DetailfoldEvent.Expand)
        assertEquals(DetailfoldMark.REJECTED, h.lastMark)
        assertEquals(0, h.stats.expandedCount)
    }

    @Test
    fun `negative paragraph total is rejected`() {
        val h = DetailfoldHost()
        h.dispatch(DetailfoldEvent.SetParagraphs(total = -4, budget = 10))
        assertEquals(DetailfoldMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(DetailfoldStage.Empty, h.stage)
    }

    @Test
    fun `reset clears paragraphs and budget back to default`() {
        val h = DetailfoldHost()
        h.dispatch(DetailfoldEvent.SetParagraphs(total = 40, budget = 12))
        h.dispatch(DetailfoldEvent.Reset)
        assertEquals(DetailfoldStage.Empty, h.stage)
        assertEquals(0, h.state.total)
        assertEquals(0, h.state.visible)
        assertEquals(20, h.state.budget)
    }

    @Test
    fun `folded count always equals total minus visible`() {
        val h = DetailfoldHost()
        h.dispatch(DetailfoldEvent.SetParagraphs(total = 17, budget = 6))
        assertEquals(17 - 6, h.state.folded)
        h.dispatch(DetailfoldEvent.SetParagraphs(total = 4, budget = 9))
        assertEquals(4 - 4, h.state.folded)
        h.dispatch(DetailfoldEvent.SetParagraphs(total = 100, budget = 50))
        assertEquals(100 - 50, h.state.folded)
    }

    @Test
    fun `expand threshold tracks current budget`() {
        val h = DetailfoldHost()
        h.dispatch(DetailfoldEvent.SetParagraphs(total = 25, budget = 8))
        assertEquals(8, h.state.expandThreshold)
        h.dispatch(DetailfoldEvent.SetParagraphs(total = 25, budget = 15))
        assertEquals(15, h.state.expandThreshold)
    }

    @Test
    fun `same budget repeated does not count as clamp`() {
        val h = DetailfoldHost()
        h.dispatch(DetailfoldEvent.SetParagraphs(total = 20, budget = 10))
        h.dispatch(DetailfoldEvent.SetParagraphs(total = 20, budget = 10))
        assertEquals(0, h.stats.clampedCount)
        assertEquals(DetailfoldStage.Ready, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = DetailfoldHost()
        h.dispatch(DetailfoldEvent.SetParagraphs(total = 12, budget = 4))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        val emptySnap = DetailfoldStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `成功计数与折叠段次快照`() {
        val h = DetailfoldHost()
        h.dispatch(DetailfoldEvent.SetParagraphs(total = 17, budget = 6))
        assertEquals(1, h.stats.successCount)
        assertEquals(11, h.stats.foldedCount)
    }
}
