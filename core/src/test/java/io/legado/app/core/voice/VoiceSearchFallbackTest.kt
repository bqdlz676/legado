package io.legado.app.core.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NAV-VOICE-01 语音搜索降级状态机测试（纯 JVM）。
 * 断言：权限拒绝 / 设备不支持 / 识别失败三条路径降级文本；录音中识别中不降级；
 * 错误描述为空回落通用失败语；权限三段式说明在位；入口恒可见。
 */
class VoiceSearchFallbackTest {

    @Test
    fun `permission denied degrades to text with reason`() {
        val outcome = VoiceSearchFallback.resolve(
            recognizerAvailable = true,
            permissionGranted = false,
            phase = VoiceSearchPhase.IDLE,
        )
        assertTrue(outcome.degradedToText)
        assertEquals(VoiceSearchPhase.FAILED, outcome.phase)
        assertEquals(VoiceSearchFallback.REASON_PERMISSION_DENIED, outcome.reason)
        assertNotNull(outcome.textHint)
    }

    @Test
    fun `recognizer unavailable degrades to text`() {
        val outcome = VoiceSearchFallback.resolve(
            recognizerAvailable = false,
            permissionGranted = true,
            phase = VoiceSearchPhase.IDLE,
        )
        assertTrue(outcome.degradedToText)
        assertEquals(VoiceSearchFallback.REASON_NO_RECOGNIZER, outcome.reason)
    }

    @Test
    fun `recording and recognizing phases do not degrade`() {
        enumValues<VoiceSearchPhase>()
            .filter { it == VoiceSearchPhase.RECORDING || it == VoiceSearchPhase.RECOGNIZING }
            .forEach { phase ->
                val outcome = VoiceSearchFallback.resolve(
                    recognizerAvailable = true,
                    permissionGranted = true,
                    phase = phase,
                )
                assertFalse("phase $phase 不应降级", outcome.degradedToText)
                assertEquals(phase, outcome.phase)
            }
    }

    @Test
    fun `completed phase is not degraded`() {
        val outcome = VoiceSearchFallback.resolve(
            recognizerAvailable = true,
            permissionGranted = true,
            phase = VoiceSearchPhase.COMPLETED,
        )
        assertFalse(outcome.degradedToText)
        assertEquals(VoiceSearchFallback.REASON_COMPLETED, outcome.reason)
    }

    @Test
    fun `recognize error falls back to text with provided reason`() {
        val outcome = VoiceSearchFallback.onRecognizeError("识别服务繁忙")
        assertTrue(outcome.degradedToText)
        assertEquals("识别服务繁忙", outcome.reason)
        assertNotNull(outcome.textHint)
    }

    @Test
    fun `blank recognize error falls back to generic reason`() {
        val outcome = VoiceSearchFallback.onRecognizeError("   ")
        assertTrue(outcome.degradedToText)
        assertEquals(VoiceSearchFallback.REASON_RECOGNIZE_FAILED, outcome.reason)
    }

    @Test
    fun `permission rationale carries scene and alternatives`() {
        val rationale = VoiceSearchFallback.permissionRationale()
        assertTrue(rationale.scene.isNotBlank())
        assertTrue(rationale.usage.isNotBlank())
        assertTrue(rationale.alternatives.isNotEmpty())
        assertTrue(rationale.keptCapabilities.isNotEmpty())
    }

    @Test
    fun `entry stays visible after degrade`() {
        assertTrue(VoiceSearchFallback.ENTRY_STAYS_VISIBLE)
    }
}
