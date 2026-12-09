package io.legado.app.ui.config.preview

import io.legado.app.core.host.ttsvoice.VoiceMark
import io.legado.app.core.host.ttsvoice.VoiceStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 音色候选匹配桥单测：经 [TtsvoicePreviewBridge] 对 core `ttsvoice` Host 做断言，
 * 覆盖精确命中 / 缺档回退 / 非法偏好 / 未载入 / 复位。
 */
class TtsvoicePreviewBridgeTest {

    private fun bridge() = TtsvoicePreviewBridge()

    @Test
    fun `initial snapshot is empty with no chosen voice`() {
        val view = bridge().snapshot()
        assertEquals(VoiceStage.Empty, view.stage)
        assertNull(view.chosen)
        assertFalse(view.loaded)
        assertEquals(0, view.stats.eventTotal)
    }

    @Test
    fun `exact language and gender matches plain ready`() {
        val bridge = bridge()
        bridge.loadCandidates(TtsvoicePreviewBridge.SampleCandidates)
        bridge.match("zh", "male")
        val view = bridge.snapshot()
        assertEquals("zh-male", view.chosen?.voiceId)
        assertFalse(requireNotNull(view.chosen).fallback)
        assertEquals(VoiceMark.PLAIN, view.lastMark)
        assertEquals(VoiceStage.Ready, view.stage)
        assertEquals(1, view.stats.finishedCount)
    }

    @Test
    fun `language only match falls back and degrades`() {
        val bridge = bridge()
        bridge.loadCandidates(TtsvoicePreviewBridge.SampleCandidates)
        bridge.match("zh", "neutral")
        val view = bridge.snapshot()
        assertEquals("zh-male", view.chosen?.voiceId)
        assertTrue(requireNotNull(view.chosen).fallback)
        assertEquals(VoiceMark.FALLBACK, view.lastMark)
        assertEquals(VoiceStage.Degraded, view.stage)
        assertEquals(1, view.stats.fallbackCount)
    }

    @Test
    fun `blank preference fails with reason`() {
        val bridge = bridge()
        bridge.loadCandidates(TtsvoicePreviewBridge.SampleCandidates)
        bridge.match("zh", "")
        val view = bridge.snapshot()
        assertEquals(VoiceStage.Failed, view.stage)
        assertEquals(VoiceMark.INVALID, view.lastMark)
        assertEquals("language and gender must be non-blank", view.reason)
        assertEquals(1, view.stats.invalidCount)
    }

    @Test
    fun `match before candidates loaded stays empty with hint`() {
        val bridge = bridge()
        bridge.match("zh", "male")
        val view = bridge.snapshot()
        assertEquals(VoiceStage.Empty, view.stage)
        assertNull(view.chosen)
        assertEquals(VoiceMark.EMPTY, view.lastMark)
        assertEquals("no-candidates", view.lastHint)
    }

    @Test
    fun `unknown language falls back to first candidate`() {
        val bridge = bridge()
        bridge.loadCandidates(TtsvoicePreviewBridge.SampleCandidates)
        bridge.match("fr", "male")
        val view = bridge.snapshot()
        assertEquals("zh-male", view.chosen?.voiceId)
        assertTrue(requireNotNull(view.chosen).fallback)
        assertEquals(VoiceMark.FALLBACK, view.lastMark)
    }

    @Test
    fun `reset clears candidates and chosen`() {
        val bridge = bridge()
        bridge.loadCandidates(TtsvoicePreviewBridge.SampleCandidates)
        bridge.match("zh", "male")
        bridge.reset()
        val view = bridge.snapshot()
        assertEquals(VoiceStage.Empty, view.stage)
        assertNull(view.chosen)
        assertTrue(view.candidates.isEmpty())
    }
}
