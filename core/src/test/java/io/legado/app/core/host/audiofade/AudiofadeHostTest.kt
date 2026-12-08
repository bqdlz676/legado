package io.legado.app.core.host.audiofade

import io.legado.app.core.host.audiofade.FadeEvent
import io.legado.app.core.host.audiofade.FadeMark
import io.legado.app.core.host.audiofade.FadeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 淡入淡出包络纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class AudiofadeHostTest {

    private fun host() = AudiofadeHost()

    private fun define(h: AudiofadeHost) {
        h.dispatch(FadeEvent.Define(fadeInStartMs = 0L, fadeInEndMs = 1000L, fadeOutStartMs = 2000L, fadeOutEndMs = 3000L))
    }

    @Test
    fun `initial state empty with zero gain`() {
        val h = host()
        assertEquals(0, h.state.gain)
        assertFalse(h.state.configured)
        assertEquals(FadeStage.Empty, h.stage)
    }

    @Test
    fun `valid define configures envelope and lands ready`() {
        val h = host()
        define(h)
        assertEquals(0, h.state.gain)
        assertEquals(FadeStage.Ready, h.stage)
    }

    @Test
    fun `probe before fade in start clamps to zero`() {
        val h = host()
        define(h)
        h.dispatch(FadeEvent.Probe(-100L))
        assertEquals(0, h.state.gain)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(FadeMark.CLAMPED, h.lastMark)
        assertEquals(FadeStage.Degraded, h.stage)
    }

    @Test
    fun `probe mid fade in yields half gain`() {
        val h = host()
        define(h)
        h.dispatch(FadeEvent.Probe(500L))
        assertEquals(500, h.state.gain)
        assertEquals(1, h.stats.rampCount)
    }

    @Test
    fun `probe at fade in end yields full gain`() {
        val h = host()
        define(h)
        h.dispatch(FadeEvent.Probe(1000L))
        assertEquals(1000, h.state.gain)
    }

    @Test
    fun `probe hold segment keeps full gain`() {
        val h = host()
        define(h)
        h.dispatch(FadeEvent.Probe(1500L))
        assertEquals(1000, h.state.gain)
        assertEquals(FadeMark.HOLD, h.lastMark)
        assertEquals(1, h.stats.holdCount)
    }

    @Test
    fun `probe mid fade out yields half gain`() {
        val h = host()
        define(h)
        h.dispatch(FadeEvent.Probe(2500L))
        assertEquals(500, h.state.gain)
    }

    @Test
    fun `probe at fade out end yields zero gain`() {
        val h = host()
        define(h)
        h.dispatch(FadeEvent.Probe(3000L))
        assertEquals(0, h.state.gain)
    }

    @Test
    fun `probe after fade out end clamps to zero`() {
        val h = host()
        define(h)
        h.dispatch(FadeEvent.Probe(3500L))
        assertEquals(0, h.state.gain)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative now clamps to zero`() {
        val h = host()
        define(h)
        h.dispatch(FadeEvent.Probe(-50L))
        assertEquals(0, h.state.gain)
        assertTrue(h.state.gain in 0..1000)
    }

    @Test
    fun `invalid fade in order fails and counts invalid`() {
        val h = host()
        h.dispatch(FadeEvent.Define(fadeInStartMs = 800L, fadeInEndMs = 100L, fadeOutStartMs = 2000L, fadeOutEndMs = 3000L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(FadeMark.INVALID, h.lastMark)
        assertEquals(FadeStage.Failed, h.stage)
    }

    @Test
    fun `reset clears envelope and restores empty`() {
        val h = host()
        define(h)
        h.dispatch(FadeEvent.Reset)
        assertFalse(h.state.configured)
        assertEquals(0, h.state.gain)
        assertEquals(FadeStage.Empty, h.stage)
    }

    @Test
    fun `probe without envelope marks off with hint`() {
        val h = host()
        h.dispatch(FadeEvent.Probe(500L))
        assertEquals(FadeMark.OFF, h.lastMark)
        assertEquals("no-envelope", h.lastHint)
        assertFalse(h.state.configured)
    }

    @Test
    fun `failed define carries reason and hint`() {
        val h = host()
        h.dispatch(FadeEvent.Define(800L, 100L, 2000L, 3000L))
        assertEquals("envelope points out of order", h.reason)
        assertEquals("invalid-envelope", h.lastHint)
    }

    @Test
    fun `failed stage is not overwritten by later valid define`() {
        val h = host()
        h.dispatch(FadeEvent.Define(800L, 100L, 2000L, 3000L))
        define(h)
        assertEquals(FadeStage.Failed, h.stage)
        assertEquals("envelope points out of order", h.reason)
    }

    @Test
    fun `snapshot records event ramp hold and zero placeholder`() {
        val h = host()
        define(h)
        h.dispatch(FadeEvent.Probe(500L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["rampCount"])
        assertEquals(0, snap["holdCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["placeholderCount"])
    }
}
