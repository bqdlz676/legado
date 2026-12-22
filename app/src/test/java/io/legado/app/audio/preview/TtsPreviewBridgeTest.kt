package io.legado.app.audio.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [TtsPreviewBridge] 试听一句桥纯 JVM 验收。 */
class TtsPreviewBridgeTest {

    private class StubSpeaker(
        private val code: Int,
        var stopped: Boolean = false,
    ) : TtsPreviewBridge.PreviewSpeaker {
        var lastText: String? = null
        var lastRate: Float = 1f
        var lastVoice: String? = null

        override fun speak(text: String, rate: Float, voiceName: String?, queueMode: Int): Int {
            lastText = text
            lastRate = rate
            lastVoice = voiceName
            return code
        }

        override fun stop() {
            stopped = true
        }
    }

    @Test
    fun `准备成功并试听，位置快照不变`() {
        val speaker = StubSpeaker(TtsPreviewBridge.SUCCESS_CODE)
        val bridge = TtsPreviewBridge(speaker)
        bridge.capturePosition(42)
        assertTrue(bridge.prepare("试听一句", 1.2f, "voice-cn"))
        val outcome = bridge.speakPreview()
        assertTrue(outcome is TtsPreviewBridge.PreviewOutcome.Success)
        assertEquals("试听一句", speaker.lastText)
        assertEquals(1.2f, speaker.lastRate)
        assertEquals("voice-cn", speaker.lastVoice)
        assertFalse(bridge.altersPosition())
        assertEquals(42, bridge.restorePosition())
    }

    @Test
    fun `试听失败静默跳过，不阻断切换`() {
        val bridge = TtsPreviewBridge(StubSpeaker(-1))
        bridge.prepare("试听一句", 1f, null)
        val outcome = bridge.speakPreview()
        assertTrue(outcome is TtsPreviewBridge.PreviewOutcome.Skipped)
    }

    @Test
    fun `未准备试听落跳过，空文本拒绝`() {
        val bridge = TtsPreviewBridge(StubSpeaker(TtsPreviewBridge.SUCCESS_CODE))
        assertTrue(bridge.speakPreview() is TtsPreviewBridge.PreviewOutcome.Skipped)
        assertFalse(bridge.prepare("  ", 1f, null))
    }

    @Test
    fun `停止试听幂等，无 AI 音色标记`() {
        val speaker = StubSpeaker(TtsPreviewBridge.SUCCESS_CODE)
        val bridge = TtsPreviewBridge(speaker)
        bridge.stopPreview()
        assertTrue(speaker.stopped)
        assertTrue(TtsPreviewBridge.NO_AI_VOICE)
        assertNull(bridge.restorePosition())
    }
}
