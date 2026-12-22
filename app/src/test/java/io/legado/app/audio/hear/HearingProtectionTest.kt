package io.legado.app.audio.hear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [HearingProtection] 听力保护纯 JVM 验收。 */
class HearingProtectionTest {

    @Test
    fun `耳机播放直接放行`() {
        val decision = HearingProtection.decide(
            route = SpeakerRoute.HEADPHONE,
            volume = 100,
            alreadyConfirmed = false,
            firstConfirmed = false,
            gateHealthy = true,
        )
        assertTrue(decision.allowed)
        assertEquals(100, decision.cappedVolume)
    }

    @Test
    fun `首次外放未确认拒绝，不强制最大音量`() {
        val decision = HearingProtection.decide(
            route = SpeakerRoute.SPEAKER,
            volume = 100,
            alreadyConfirmed = false,
            firstConfirmed = false,
            gateHealthy = true,
        )
        assertFalse(decision.allowed)
        assertEquals(HearingProtection.MAX_SAFE_VOLUME, decision.cappedVolume)
    }

    @Test
    fun `确认组件不健康不自动外放`() {
        val decision = HearingProtection.decide(
            route = SpeakerRoute.SPEAKER,
            volume = 80,
            alreadyConfirmed = true,
            firstConfirmed = true,
            gateHealthy = false,
        )
        assertFalse(decision.allowed)
    }

    @Test
    fun `已确认外放钳在安全上限`() {
        val decision = HearingProtection.decide(
            route = SpeakerRoute.SPEAKER,
            volume = 100,
            alreadyConfirmed = true,
            firstConfirmed = true,
            gateHealthy = true,
        )
        assertTrue(decision.allowed)
        assertEquals(HearingProtection.MAX_SAFE_VOLUME, decision.cappedVolume)
    }

    @Test
    fun `本次确认通过即允许`() {
        val decision = HearingProtection.decide(
            route = SpeakerRoute.SPEAKER,
            volume = 60,
            alreadyConfirmed = false,
            firstConfirmed = true,
            gateHealthy = true,
        )
        assertTrue(decision.allowed)
        assertEquals(60, decision.cappedVolume)
    }
}
