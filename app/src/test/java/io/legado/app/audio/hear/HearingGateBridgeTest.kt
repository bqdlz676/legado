package io.legado.app.audio.hear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [HearingGateBridge] 会话态裁决纯 JVM 验收。 */
class HearingGateBridgeTest {

    @Test
    fun `耳机路径直接放行`() {
        val gate = HearingGateBridge()
        val decision = gate.decide(SpeakerRoute.HEADPHONE, 100, firstConfirmed = false)
        assertTrue(decision.allowed)
        assertEquals(100, decision.cappedVolume)
    }

    @Test
    fun `首次外放未确认拒绝`() {
        val gate = HearingGateBridge()
        val decision = gate.decide(SpeakerRoute.SPEAKER, 100, firstConfirmed = false)
        assertFalse(decision.allowed)
        assertEquals(HearingProtection.MAX_SAFE_VOLUME, decision.cappedVolume)
    }

    @Test
    fun `本次确认通过后再次外放放行并记已确认`() {
        val gate = HearingGateBridge()
        val first = gate.decide(SpeakerRoute.SPEAKER, 70, firstConfirmed = true)
        assertTrue(first.allowed)
        val second = gate.decide(SpeakerRoute.SPEAKER, 100, firstConfirmed = false)
        assertTrue(second.allowed)
        assertEquals(HearingProtection.MAX_SAFE_VOLUME, second.cappedVolume)
    }

    @Test
    fun `确认组件不健康不自动外放`() {
        val gate = HearingGateBridge()
        gate.markGateUnhealthy()
        val decision = gate.decide(SpeakerRoute.SPEAKER, 80, firstConfirmed = true)
        assertFalse(decision.allowed)
    }

    @Test
    fun `复位后重新走首次确认`() {
        val gate = HearingGateBridge()
        gate.decide(SpeakerRoute.SPEAKER, 70, firstConfirmed = true)
        gate.reset()
        val decision = gate.decide(SpeakerRoute.SPEAKER, 100, firstConfirmed = false)
        assertFalse(decision.allowed)
    }
}
