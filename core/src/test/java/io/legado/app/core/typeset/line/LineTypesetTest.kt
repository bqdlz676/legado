package io.legado.app.core.typeset.line

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行内数值层单测（纯 JVM，只用 org.junit）。
 * 覆盖：行内片段标记、行末可塞与溢出、行首闭标点两档动作、一行留痕累计。
 */
class LineTypesetTest {

    private val charWidth = 100f

    // —— LineBox 片段标记 ——

    @Test
    fun `head box flags head only`() {
        val box = LineBox.head(start = 0, width = charWidth)
        assertTrue(box.isLineHead)
        assertFalse(box.isLineTail)
        assertFalse(box.isMiddle)
    }

    @Test
    fun `tail box flags tail only`() {
        val box = LineBox.tail(start = 3, width = charWidth)
        assertFalse(box.isLineHead)
        assertTrue(box.isLineTail)
    }

    @Test
    fun `middle box flags neither`() {
        val box = LineBox.middle(start = 1, width = charWidth)
        assertFalse(box.isLineHead)
        assertFalse(box.isLineTail)
        assertTrue(box.isMiddle)
    }

    @Test
    fun `single box flags both ends`() {
        val box = LineBox.single(start = 0, width = charWidth)
        assertTrue(box.isLineHead)
        assertTrue(box.isLineTail)
    }

    // —— LineEndFit 行末容纳 ——

    @Test
    fun `exact fit reports zero free and fits`() {
        val result = LineEndFit.assess(remainingWidth = 100f, charWidth = 100f, trailingSpacing = 0f)
        assertTrue(result.fits)
        assertEquals(0f, result.free, 1e-6f)
        assertEquals(0f, result.overflow, 1e-6f)
    }

    @Test
    fun `squeeze recovery makes tight char fit`() {
        val result = LineEndFit.assess(
            remainingWidth = 80f,
            charWidth = 100f,
            trailingSpacing = 0f,
            squeezeRecovery = 20f,
        )
        assertTrue(result.fits)
        assertEquals(0f, result.free, 1e-6f)
    }

    @Test
    fun `overflow returns negative free and positive overflow`() {
        val result = LineEndFit.assess(remainingWidth = 80f, charWidth = 100f, trailingSpacing = 0f)
        assertFalse(result.fits)
        assertEquals(-20f, result.free, 1e-6f)
        assertEquals(20f, result.overflow, 1e-6f)
    }

    @Test
    fun `trailing spacing counts against remaining`() {
        val result = LineEndFit.assess(remainingWidth = 100f, charWidth = 90f, trailingSpacing = 10f)
        assertTrue(result.fits)
        assertEquals(0f, result.free, 1e-6f)
    }

    // —— LineHeadFix 行首闭标点两档 ——

    @Test
    fun `close punctuation hang mode suggests hang head`() {
        val action = LineHeadFix.advise(0x3002, HeadMode.HANG, charWidth)
        assertEquals(HeadAction.HANG_HEAD, action.action)
        assertEquals(50f, action.amount, 1e-6f)
    }

    @Test
    fun `close punctuation retract mode suggests retract head`() {
        val action = LineHeadFix.advise(0x3002, HeadMode.RETRACT, charWidth)
        assertEquals(HeadAction.RETRACT_HEAD, action.action)
        assertEquals(50f, action.amount, 1e-6f)
    }

    @Test
    fun `non close punctuation needs no fix`() {
        val action = LineHeadFix.advise('汉'.code, HeadMode.HANG, charWidth)
        assertEquals(HeadAction.NONE, action.action)
        assertEquals(0f, action.amount, 1e-6f)
    }

    // —— TypesetTrace 一行留痕 ——

    @Test
    fun `empty trace defaults to zero`() {
        val trace = TypesetTrace.EMPTY
        assertEquals(0, trace.charCount)
        assertEquals(0, trace.squeezeCount)
        assertEquals(0f, trace.spacingTotal, 1e-6f)
        assertEquals(0f, trace.correction, 1e-6f)
    }

    @Test
    fun `recorder accumulates squeeze spacing and correction`() {
        val recorder = TypesetTraceRecorder(initialCharCount = 7)
        recorder.recordSqueeze(20f)
        recorder.recordSqueeze(10f)
        recorder.recordSpacing(25f)
        recorder.recordCorrection(5f)
        val trace = recorder.snapshot()
        assertEquals(7, trace.charCount)
        assertEquals(2, trace.squeezeCount)
        assertEquals(25f, trace.spacingTotal, 1e-6f)
        assertEquals(35f, trace.correction, 1e-6f)
    }

    @Test
    fun `negative recorded amounts clamp to zero`() {
        val recorder = TypesetTraceRecorder()
        recorder.recordSpacing(-12f)
        recorder.recordCorrection(-8f)
        val trace = recorder.snapshot()
        assertEquals(0f, trace.spacingTotal, 1e-6f)
        assertEquals(0f, trace.correction, 1e-6f)
    }
}
