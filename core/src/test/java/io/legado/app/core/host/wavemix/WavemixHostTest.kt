package io.legado.app.core.host.wavemix

import io.legado.app.core.host.wavemix.MixEvent
import io.legado.app.core.host.wavemix.MixMark
import io.legado.app.core.host.wavemix.MixStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 两段动效叠加纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class WavemixHostTest {

    private fun host() = WavemixHost()

    @Test
    fun `initial state empty with no fallback`() {
        val h = host()
        assertFalse(h.state.configured)
        assertFalse(h.state.usedFallback)
        assertEquals(MixStage.Empty, h.stage)
    }

    @Test
    fun `equal weights blend both segments`() {
        val h = host()
        h.dispatch(
            MixEvent.Blend(
                mainX = 10.0, mainY = 20.0, mainAlpha = 0.6,
                altX = 30.0, altY = 40.0, altAlpha = 0.8,
                mainWeight = 0.5, altWeight = 0.5, nowMs = 0L,
            ),
        )
        assertEquals(20.0, h.state.x, 1e-9)
        assertEquals(30.0, h.state.y, 1e-9)
        assertEquals(0.7, h.state.alpha, 1e-9)
        assertFalse(h.state.usedFallback)
        assertEquals(MixMark.MIXED, h.lastMark)
        assertEquals(MixStage.Ready, h.stage)
    }

    @Test
    fun `main only weight keeps main segment`() {
        val h = host()
        h.dispatch(
            MixEvent.Blend(
                mainX = 10.0, mainY = 20.0, mainAlpha = 0.6,
                altX = 30.0, altY = 40.0, altAlpha = 0.8,
                mainWeight = 1.0, altWeight = 0.0, nowMs = 1L,
            ),
        )
        assertEquals(10.0, h.state.x, 1e-9)
        assertEquals(20.0, h.state.y, 1e-9)
        assertEquals(0.6, h.state.alpha, 1e-9)
        assertEquals(MixMark.MIXED, h.lastMark)
    }

    @Test
    fun `alt only weight keeps alt segment`() {
        val h = host()
        h.dispatch(
            MixEvent.Blend(
                mainX = 10.0, mainY = 20.0, mainAlpha = 0.6,
                altX = 30.0, altY = 40.0, altAlpha = 0.8,
                mainWeight = 0.0, altWeight = 1.0, nowMs = 2L,
            ),
        )
        assertEquals(30.0, h.state.x, 1e-9)
        assertEquals(40.0, h.state.y, 1e-9)
        assertEquals(0.8, h.state.alpha, 1e-9)
    }

    @Test
    fun `zero weight sum falls back to main segment`() {
        val h = host()
        h.dispatch(
            MixEvent.Blend(
                mainX = 10.0, mainY = 20.0, mainAlpha = 0.6,
                altX = 30.0, altY = 40.0, altAlpha = 0.8,
                mainWeight = 0.0, altWeight = 0.0, nowMs = 3L,
            ),
        )
        assertEquals(10.0, h.state.x, 1e-9)
        assertEquals(20.0, h.state.y, 1e-9)
        assertEquals(0.6, h.state.alpha, 1e-9)
        assertTrue(h.state.usedFallback)
        assertEquals(MixMark.FALLBACK, h.lastMark)
        assertEquals(1, h.stats.fallbackCount)
    }

    @Test
    fun `negative main weight clamps to zero and degrades`() {
        val h = host()
        h.dispatch(
            MixEvent.Blend(
                mainX = 10.0, mainY = 20.0, mainAlpha = 0.6,
                altX = 30.0, altY = 40.0, altAlpha = 0.8,
                mainWeight = -0.2, altWeight = 0.8, nowMs = 4L,
            ),
        )
        assertEquals(30.0, h.state.x, 1e-9)
        assertEquals(40.0, h.state.y, 1e-9)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(MixStage.Degraded, h.stage)
    }

    @Test
    fun `negative alt weight clamps to zero`() {
        val h = host()
        h.dispatch(
            MixEvent.Blend(
                mainX = 10.0, mainY = 20.0, mainAlpha = 0.6,
                altX = 30.0, altY = 40.0, altAlpha = 0.8,
                mainWeight = 0.7, altWeight = -0.3, nowMs = 5L,
            ),
        )
        assertEquals(10.0, h.state.x, 1e-9)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `non finite alpha fails and counts invalid`() {
        val h = host()
        h.dispatch(
            MixEvent.Blend(
                mainX = 10.0, mainY = 20.0, mainAlpha = Double.NaN,
                altX = 30.0, altY = 40.0, altAlpha = 0.8,
                mainWeight = 0.5, altWeight = 0.5, nowMs = 6L,
            ),
        )
        assertEquals(1, h.stats.invalidCount)
        assertEquals(MixMark.INVALID, h.lastMark)
        assertEquals(MixStage.Failed, h.stage)
    }

    @Test
    fun `non finite weight fails`() {
        val h = host()
        h.dispatch(
            MixEvent.Blend(
                mainX = 10.0, mainY = 20.0, mainAlpha = 0.6,
                altX = 30.0, altY = 40.0, altAlpha = 0.8,
                mainWeight = Double.POSITIVE_INFINITY, altWeight = 0.5, nowMs = 7L,
            ),
        )
        assertEquals(1, h.stats.invalidCount)
        assertEquals(MixStage.Failed, h.stage)
    }

    @Test
    fun `fallback result keeps fallback flag on next mixed blend`() {
        val h = host()
        h.dispatch(
            MixEvent.Blend(
                mainX = 10.0, mainY = 20.0, mainAlpha = 0.6,
                altX = 30.0, altY = 40.0, altAlpha = 0.8,
                mainWeight = 0.0, altWeight = 0.0, nowMs = 8L,
            ),
        )
        h.dispatch(
            MixEvent.Blend(
                mainX = 10.0, mainY = 20.0, mainAlpha = 0.6,
                altX = 30.0, altY = 40.0, altAlpha = 0.8,
                mainWeight = 1.0, altWeight = 1.0, nowMs = 9L,
            ),
        )
        assertFalse(h.state.usedFallback)
        assertEquals(20.0, h.state.x, 1e-9)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        h.dispatch(
            MixEvent.Blend(
                mainX = 10.0, mainY = 20.0, mainAlpha = 0.6,
                altX = 30.0, altY = 40.0, altAlpha = 0.8,
                mainWeight = 0.5, altWeight = 0.5, nowMs = 10L,
            ),
        )
        h.dispatch(MixEvent.Reset)
        assertFalse(h.state.configured)
        assertEquals(MixStage.Empty, h.stage)
    }

    @Test
    fun `blend counts one event and one blend`() {
        val h = host()
        h.dispatch(
            MixEvent.Blend(
                mainX = 1.0, mainY = 2.0, mainAlpha = 0.3,
                altX = 3.0, altY = 4.0, altAlpha = 0.5,
                mainWeight = 1.0, altWeight = 1.0, nowMs = 11L,
            ),
        )
        assertEquals(1, h.stats.eventTotal)
        assertEquals(1, h.stats.blendCount)
    }

    @Test
    fun `reset keeps accumulated blend and event totals`() {
        val h = host()
        h.dispatch(
            MixEvent.Blend(
                mainX = 10.0, mainY = 20.0, mainAlpha = 0.6,
                altX = 30.0, altY = 40.0, altAlpha = 0.8,
                mainWeight = 0.5, altWeight = 0.5, nowMs = 12L,
            ),
        )
        h.dispatch(MixEvent.Reset)
        assertEquals(1, h.stats.blendCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `failed stage not overwritten by later legal blend`() {
        val h = host()
        h.dispatch(
            MixEvent.Blend(
                mainX = 10.0, mainY = 20.0, mainAlpha = Double.NaN,
                altX = 30.0, altY = 40.0, altAlpha = 0.8,
                mainWeight = 0.5, altWeight = 0.5, nowMs = 13L,
            ),
        )
        h.dispatch(
            MixEvent.Blend(
                mainX = 10.0, mainY = 20.0, mainAlpha = 0.6,
                altX = 30.0, altY = 40.0, altAlpha = 0.8,
                mainWeight = 0.5, altWeight = 0.5, nowMs = 14L,
            ),
        )
        assertEquals(MixStage.Failed, h.stage)
    }
}
