package io.legado.app.core.host.sigalign

import io.legado.app.core.host.sigalign.SigAlignEvent
import io.legado.app.core.host.sigalign.SigAlignMark
import io.legado.app.core.host.sigalign.SigAlignStage
import io.legado.app.core.host.sigalign.SigalignHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折标对位状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SigalignHostTest {

    private fun align(markPos: Int, pageHeight: Int, glyphHeight: Int, nowMs: Long = 0L) =
        SigAlignEvent.Align(
            markPos = markPos,
            pageHeight = pageHeight,
            glyphHeight = glyphHeight,
            nowMs = nowMs,
        )

    @Test
    fun `normal alignment no press`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = 100, pageHeight = 300, glyphHeight = 20))
        assertEquals(200, h.state.distanceToCut)
        assertEquals(10, h.state.glyphHalf)
        assertFalse(h.state.pressGlyph)
        assertEquals(282, h.state.suggestedPos)
        assertEquals(SigAlignStage.Ready, h.stage)
        assertEquals(SigAlignMark.READY, h.lastMark)
    }

    @Test
    fun `close to cut presses glyph`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = 295, pageHeight = 300, glyphHeight = 20))
        assertEquals(5, h.state.distanceToCut)
        assertEquals(10, h.state.glyphHalf)
        assertTrue(h.state.pressGlyph)
        assertEquals(SigAlignStage.Degraded, h.stage)
        assertEquals(SigAlignMark.PRESS, h.lastMark)
    }

    @Test
    fun `distance equal half does not press`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = 290, pageHeight = 300, glyphHeight = 20))
        assertEquals(10, h.state.distanceToCut)
        assertFalse(h.state.pressGlyph)
        assertEquals(SigAlignStage.Ready, h.stage)
    }

    @Test
    fun `odd glyph height integer half`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = 100, pageHeight = 300, glyphHeight = 21))
        assertEquals(10, h.state.glyphHalf)
    }

    @Test
    fun `height zero falls empty`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = 10, pageHeight = 0, glyphHeight = 20))
        assertEquals(SigAlignStage.Empty, h.stage)
        assertEquals(SigAlignMark.HEIGHT_ZERO, h.lastMark)
        assertEquals("sig-align-height-zero", h.lastHint)
    }

    @Test
    fun `glyph zero fails division guard`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = 100, pageHeight = 300, glyphHeight = 0))
        assertEquals(SigAlignStage.Failed, h.stage)
        assertEquals(SigAlignMark.GLYPH_ZERO, h.lastMark)
        assertEquals(2, h.reasonCode)
    }

    @Test
    fun `negative height fails`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = 10, pageHeight = -1, glyphHeight = 20))
        assertEquals(SigAlignStage.Failed, h.stage)
        assertEquals(SigAlignMark.INVALID, h.lastMark)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `negative mark fails`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = -1, pageHeight = 300, glyphHeight = 20))
        assertEquals(SigAlignStage.Failed, h.stage)
        assertEquals(SigAlignMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative glyph fails`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = 100, pageHeight = 300, glyphHeight = -2))
        assertEquals(SigAlignStage.Failed, h.stage)
        assertEquals(SigAlignMark.INVALID, h.lastMark)
    }

    @Test
    fun `suggested position clamps low`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = 4, pageHeight = 8, glyphHeight = 6))
        // rawSuggested=8−(3+8)=−3<0 钳到 0（Host.kt:93-97）；距下切口=8−4=4，半字高=3，4<3 不压字（Host.kt:90-92）。
        assertEquals(0, h.state.suggestedPos)
        assertFalse(h.state.pressGlyph)
    }

    @Test
    fun `mark beyond height presses`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = 320, pageHeight = 300, glyphHeight = 20))
        assertEquals(-20, h.state.distanceToCut)
        assertTrue(h.state.pressGlyph)
        assertEquals(SigAlignStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears result`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = 295, pageHeight = 300, glyphHeight = 20))
        h.dispatch(SigAlignEvent.Reset)
        assertEquals(0, h.state.pageHeight)
        assertFalse(h.state.pressGlyph)
        assertEquals(SigAlignStage.Empty, h.stage)
    }

    @Test
    fun `stats accumulate press and glyph`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = 295, pageHeight = 300, glyphHeight = 20))
        h.dispatch(align(markPos = 100, pageHeight = 300, glyphHeight = 20))
        assertEquals(1, h.stats.pressCount)
        assertEquals(2, h.stats.alignTotal)
        assertEquals(40, h.stats.glyphTotal)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot keys match`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = 100, pageHeight = 300, glyphHeight = 20))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(1, snap["alignTotal"])
        assertEquals(20, snap["glyphTotal"])
    }

    @Test
    fun `half of three is one`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = 100, pageHeight = 300, glyphHeight = 3))
        assertEquals(1, h.state.glyphHalf)
    }

    @Test
    fun `suggested position never above page height`() {
        val h = SigalignHost()
        h.dispatch(align(markPos = 1, pageHeight = 300, glyphHeight = 2))
        assertTrue(h.state.suggestedPos <= 300)
        assertTrue(h.state.suggestedPos >= 0)
        assertEquals(291, h.state.suggestedPos)
    }
}
