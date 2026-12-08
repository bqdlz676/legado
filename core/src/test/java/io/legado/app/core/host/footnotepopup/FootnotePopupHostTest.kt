package io.legado.app.core.host.footnotepopup

import io.legado.app.core.host.footnotepopup.Footnote
import io.legado.app.core.host.footnotepopup.FootnotePopupHost
import io.legado.app.core.host.footnotepopup.PopupEvent
import io.legado.app.core.host.footnotepopup.PopupMark
import io.legado.app.core.host.footnotepopup.PopupStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 脚注弹窗状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FootnotePopupHostTest {

    private fun host() = FootnotePopupHost()

    private fun sampleNotes(): List<Footnote> = listOf(
        Footnote(id = "n1", label = "注 1", text = "一曰抱一，二曰守中。"),
        Footnote(id = "n2", label = "注 2", text = ""),
    )

    @Test
    fun `initial state is empty with empty phase`() {
        val h = host()
        assertEquals(PopupStage.Empty, h.stage)
        assertEquals("EMPTY", h.state.phase)
        assertNull(h.state.openedId)
    }

    @Test
    fun `data ready enters ready`() {
        val h = host()
        h.dispatch(PopupEvent.DataReady(sampleNotes()))
        assertEquals(PopupStage.Ready, h.stage)
        assertEquals(2, h.state.footnotes.size)
    }

    @Test
    fun `open existing footnote enters open phase`() {
        val h = host()
        h.dispatch(PopupEvent.DataReady(sampleNotes()))
        h.dispatch(PopupEvent.Open(id = "n1", anchorY = 120))
        assertEquals("OPEN", h.state.phase)
        assertEquals("n1", h.state.openedId)
    }

    @Test
    fun `open unknown id is rejected and opened id untouched`() {
        val h = host()
        h.dispatch(PopupEvent.DataReady(sampleNotes()))
        h.dispatch(PopupEvent.Open(id = "n1", anchorY = 80))
        h.dispatch(PopupEvent.Open(id = "nX", anchorY = 300))
        assertEquals("n1", h.state.openedId)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PopupMark.REJECTED, h.lastMark)
    }

    @Test
    fun `anchor below zero clamps to minimum and degrades`() {
        val h = host()
        h.dispatch(PopupEvent.DataReady(sampleNotes()))
        h.dispatch(PopupEvent.Open(id = "n1", anchorY = -50))
        assertEquals(FootnotePopupHost.ANCHOR_MIN, h.state.anchorY)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(PopupStage.Degraded, h.stage)
        assertEquals(PopupMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `anchor above ceiling clamps to maximum`() {
        val h = host()
        h.dispatch(PopupEvent.DataReady(sampleNotes()))
        h.dispatch(PopupEvent.Open(id = "n1", anchorY = 12000))
        assertEquals(FootnotePopupHost.ANCHOR_MAX, h.state.anchorY)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `close clears opened id and anchor but keeps cache`() {
        val h = host()
        h.dispatch(PopupEvent.DataReady(sampleNotes()))
        h.dispatch(PopupEvent.Open(id = "n1", anchorY = 90))
        h.dispatch(PopupEvent.Close)
        assertNull(h.state.openedId)
        assertEquals(0, h.state.anchorY)
        assertEquals(2, h.state.footnotes.size)
        assertEquals("CLOSED", h.state.phase)
    }

    @Test
    fun `reopen same id after close counts as cache hit`() {
        val h = host()
        h.dispatch(PopupEvent.DataReady(sampleNotes()))
        h.dispatch(PopupEvent.Open(id = "n1", anchorY = 90))
        h.dispatch(PopupEvent.Close)
        h.dispatch(PopupEvent.Open(id = "n1", anchorY = 95))
        assertEquals(1, h.stats.hitCount)
        assertEquals(PopupMark.HIT, h.lastMark)
    }

    @Test
    fun `repeated data ready overwrites same id and counts overwrite`() {
        val h = host()
        h.dispatch(PopupEvent.DataReady(sampleNotes()))
        val again = listOf(Footnote(id = "n1", label = "注 1 改", text = "更新后的正文。"))
        h.dispatch(PopupEvent.DataReady(again))
        assertEquals(1, h.stats.overwriteCount)
        assertEquals("更新后的正文。", h.state.footnotes["n1"]?.text)
    }

    @Test
    fun `empty text footnote still opens and marks empty note`() {
        val h = host()
        h.dispatch(PopupEvent.DataReady(sampleNotes()))
        h.dispatch(PopupEvent.Open(id = "n2", anchorY = 60))
        assertEquals("EMPTY_NOTE", h.state.phase)
        assertEquals(1, h.stats.emptyNoteCount)
        assertEquals(PopupMark.EMPTY_NOTE, h.lastMark)
    }

    @Test
    fun `data missing after data ready enters failed and retains cache`() {
        val h = host()
        h.dispatch(PopupEvent.DataReady(sampleNotes()))
        h.dispatch(PopupEvent.DataMissing(reason = "offline"))
        assertEquals(PopupStage.Failed, h.stage)
        assertEquals(2, h.state.footnotes.size)
    }

    @Test
    fun `data ready after missing clears failed`() {
        val h = host()
        h.dispatch(PopupEvent.DataReady(sampleNotes()))
        h.dispatch(PopupEvent.DataMissing(reason = "offline"))
        h.dispatch(PopupEvent.DataReady(sampleNotes()))
        assertEquals(PopupStage.Ready, h.stage)
    }

    @Test
    fun `reset restores empty snapshot while stats are retained`() {
        val h = host()
        h.dispatch(PopupEvent.DataReady(sampleNotes()))
        h.dispatch(PopupEvent.Open(id = "n1", anchorY = 70))
        h.dispatch(PopupEvent.Reset)
        assertEquals(PopupStage.Empty, h.stage)
        assertTrue(h.state.footnotes.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `open unknown id after close still rejected`() {
        val h = host()
        h.dispatch(PopupEvent.DataReady(sampleNotes()))
        h.dispatch(PopupEvent.Open(id = "n1", anchorY = 70))
        h.dispatch(PopupEvent.Close)
        h.dispatch(PopupEvent.Open(id = "nQ", anchorY = 70))
        assertNull(h.state.openedId)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `锚点边界含等号合法不钳制`() {
        val lo = host()
        lo.dispatch(PopupEvent.DataReady(sampleNotes()))
        lo.dispatch(PopupEvent.Open(id = "n1", anchorY = FootnotePopupHost.ANCHOR_MIN))
        assertEquals(FootnotePopupHost.ANCHOR_MIN, lo.state.anchorY)
        assertEquals(0, lo.stats.clampedCount)
        assertEquals(PopupMark.PLAIN, lo.lastMark)

        val hi = host()
        hi.dispatch(PopupEvent.DataReady(sampleNotes()))
        hi.dispatch(PopupEvent.Open(id = "n1", anchorY = FootnotePopupHost.ANCHOR_MAX))
        assertEquals(FootnotePopupHost.ANCHOR_MAX, hi.state.anchorY)
        assertEquals(0, hi.stats.clampedCount)
    }

    @Test
    fun `综合批次命中空注拒收覆盖计数回查`() {
        val h = host()
        h.dispatch(PopupEvent.DataReady(sampleNotes()))
        h.dispatch(PopupEvent.Open(id = "n1", anchorY = 120))
        h.dispatch(PopupEvent.Close)
        h.dispatch(PopupEvent.Open(id = "n1", anchorY = 120))
        h.dispatch(PopupEvent.Open(id = "n2", anchorY = 60))
        h.dispatch(PopupEvent.Open(id = "nX", anchorY = 60))
        h.dispatch(PopupEvent.DataReady(listOf(Footnote(id = "n1", label = "注 1 改", text = "更新后的正文。"))))
        val s = h.stats
        assertEquals(7, s.eventTotal)
        assertEquals(1, s.hitCount)
        assertEquals(1, s.emptyNoteCount)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.overwriteCount)
        assertEquals(0, s.clampedCount)

        h.dispatch(PopupEvent.Reset)
        assertEquals(7, h.stats.eventTotal)
        assertTrue(h.state.footnotes.isEmpty())
    }
}
