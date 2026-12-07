package io.legado.app.core.host.sigblank

import io.legado.app.core.host.sigblank.BlankKind
import io.legado.app.core.host.sigblank.SigBlankEvent
import io.legado.app.core.host.sigblank.SigBlankMark
import io.legado.app.core.host.sigblank.SigBlankStage
import io.legado.app.core.host.sigblank.SigblankHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折标空态状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SigblankHostTest {

    private fun inspect(sigNo: Int, pagesPerSig: Int, pageHeight: Int, nowMs: Long = 0L) =
        SigBlankEvent.Inspect(
            sigNo = sigNo,
            pagesPerSig = pagesPerSig,
            pageHeight = pageHeight,
            nowMs = nowMs,
        )

    @Test
    fun `all valid ready`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = 1, pagesPerSig = 16, pageHeight = 200))
        assertEquals(SigBlankStage.Ready, h.stage)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.advice)
        assertFalse(h.state.blocked)
    }

    @Test
    fun `sig zero empty`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = 0, pagesPerSig = 16, pageHeight = 200))
        assertEquals(SigBlankStage.Empty, h.stage)
        assertEquals(BlankKind.SIG_ZERO, h.state.kind)
        assertEquals("sig-blank-sig-zero", h.state.copyKey)
        assertTrue(h.state.advice.contains("帖号"))
        assertTrue(h.state.blocked)
        assertEquals(SigBlankMark.SIG_ZERO, h.lastMark)
    }

    @Test
    fun `pages zero empty`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = 2, pagesPerSig = 0, pageHeight = 200))
        assertEquals(SigBlankStage.Empty, h.stage)
        assertEquals(BlankKind.PAGES_ZERO, h.state.kind)
        assertEquals("sig-blank-pages-zero", h.state.copyKey)
        assertTrue(h.state.blocked)
    }

    @Test
    fun `height illegal empty`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = 2, pagesPerSig = 16, pageHeight = -1))
        assertEquals(SigBlankStage.Empty, h.stage)
        assertEquals(BlankKind.HEIGHT_ILLEGAL, h.state.kind)
        assertEquals("sig-blank-height-illegal", h.state.copyKey)
        assertTrue(h.state.blocked)
    }

    @Test
    fun `height zero illegal`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = 2, pagesPerSig = 16, pageHeight = 0))
        assertEquals(BlankKind.HEIGHT_ILLEGAL, h.state.kind)
        assertEquals("sig-blank-height-illegal", h.state.copyKey)
    }

    @Test
    fun `negative sig fails`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = -1, pagesPerSig = 16, pageHeight = 200))
        assertEquals(SigBlankStage.Failed, h.stage)
        assertEquals(SigBlankMark.INVALID, h.lastMark)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `negative pages fails`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = 2, pagesPerSig = -2, pageHeight = 200))
        assertEquals(SigBlankStage.Failed, h.stage)
        assertEquals(SigBlankMark.INVALID, h.lastMark)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `priority sig zero beats pages zero`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = 0, pagesPerSig = 0, pageHeight = 200))
        assertEquals(BlankKind.SIG_ZERO, h.state.kind)
    }

    @Test
    fun `priority pages zero beats height bad`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = 1, pagesPerSig = 0, pageHeight = -1))
        assertEquals(BlankKind.PAGES_ZERO, h.state.kind)
    }

    @Test
    fun `short height degraded`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = 1, pagesPerSig = 16, pageHeight = 12))
        assertEquals(SigBlankStage.Degraded, h.stage)
        assertEquals(SigBlankMark.SHORT, h.lastMark)
        assertEquals("sig-blank-short-height", h.state.copyKey)
        assertFalse(h.state.blocked)
    }

    @Test
    fun `height exactly twenty ready`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = 1, pagesPerSig = 16, pageHeight = 20))
        assertEquals(SigBlankStage.Ready, h.stage)
        assertEquals(BlankKind.NONE, h.state.kind)
    }

    @Test
    fun `reset clears`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = 0, pagesPerSig = 16, pageHeight = 200))
        h.dispatch(SigBlankEvent.Reset)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertFalse(h.state.blocked)
        assertEquals(SigBlankStage.Empty, h.stage)
        assertEquals("", h.lastHint)
    }

    @Test
    fun `stats counters per blank kind`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = 0, pagesPerSig = 16, pageHeight = 200))
        h.dispatch(inspect(sigNo = 2, pagesPerSig = 0, pageHeight = 200))
        h.dispatch(inspect(sigNo = 2, pagesPerSig = 16, pageHeight = -1))
        assertEquals(3, h.stats.blankCount)
        assertEquals(1, h.stats.sigZeroCount)
        assertEquals(1, h.stats.pagesZeroCount)
        assertEquals(1, h.stats.heightBadCount)
    }

    @Test
    fun `snapshot keys match`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = 1, pagesPerSig = 16, pageHeight = 200))
        val snap = h.stats.snapshot()
        assertEquals(7, snap.size)
        assertEquals(1, snap["inspectTotal"])
        assertEquals(0, snap["blankCount"])
    }

    @Test
    fun `ready batch inspect total`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = 1, pagesPerSig = 16, pageHeight = 200))
        h.dispatch(inspect(sigNo = 2, pagesPerSig = 16, pageHeight = 240))
        assertEquals(2, h.stats.inspectTotal)
        assertEquals(0, h.stats.blankCount)
    }

    @Test
    fun `raw inputs preserved`() {
        val h = SigblankHost()
        h.dispatch(inspect(sigNo = 7, pagesPerSig = 24, pageHeight = 180))
        assertEquals(7, h.state.sigNo)
        assertEquals(24, h.state.pagesPerSig)
        assertEquals(180, h.state.pageHeight)
    }
}
