package io.legado.app.core.host.chapfade

import io.legado.app.core.host.chapfade.FadeEvent
import io.legado.app.core.host.chapfade.FadeMark
import io.legado.app.core.host.chapfade.FadeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节淡入淡出纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ChapfadeHostTest {

    private fun host() = ChapfadeHost()

    private fun configure(h: ChapfadeHost, ease: FadeEase = FadeEase.LINEAR, durationMs: Long = 1000L) {
        h.dispatch(FadeEvent.Configure(durationMs = durationMs, ease = ease))
    }

    @Test
    fun `initial state empty with zero gain and remain`() {
        val h = host()
        assertEquals(0, h.frame.gain)
        assertEquals(0L, h.frame.remainMs)
        assertFalse(h.frame.configured)
        assertEquals(FadeStage.Empty, h.stage)
    }

    @Test
    fun `valid configure lands ready with full remain`() {
        val h = host()
        configure(h)
        assertTrue(h.frame.configured)
        assertEquals(0, h.frame.gain)
        assertEquals(1000L, h.frame.remainMs)
        assertEquals(FadeStage.Ready, h.stage)
    }

    @Test
    fun `linear probe at half yields half gain and half remain`() {
        val h = host()
        configure(h)
        h.dispatch(FadeEvent.Probe(progress = 500, nowMs = 0L))
        assertEquals(500, h.frame.gain)
        assertEquals(500L, h.frame.remainMs)
        assertEquals(FadeMark.LINEAR, h.lastMark)
        assertEquals(1, h.stats.linearCount)
    }

    @Test
    fun `linear probe at start keeps zero gain and full remain`() {
        val h = host()
        configure(h)
        h.dispatch(FadeEvent.Probe(progress = 0, nowMs = 0L))
        assertEquals(0, h.frame.gain)
        assertEquals(1000L, h.frame.remainMs)
        assertEquals(1, h.stats.edgeCount)
    }

    @Test
    fun `linear probe at end yields full gain and zero remain`() {
        val h = host()
        configure(h)
        h.dispatch(FadeEvent.Probe(progress = 1000, nowMs = 0L))
        assertEquals(1000, h.frame.gain)
        assertEquals(0L, h.frame.remainMs)
        assertEquals(1, h.stats.edgeCount)
    }

    @Test
    fun `ease in at half yields quarter gain`() {
        val h = host()
        configure(h, ease = FadeEase.EASE_IN)
        h.dispatch(FadeEvent.Probe(progress = 500, nowMs = 0L))
        assertEquals(250, h.frame.gain)
        assertEquals(FadeMark.IN, h.lastMark)
        assertEquals(1, h.stats.easedCount)
    }

    @Test
    fun `ease out at half yields three quarter gain`() {
        val h = host()
        configure(h, ease = FadeEase.EASE_OUT)
        h.dispatch(FadeEvent.Probe(progress = 500, nowMs = 0L))
        assertEquals(750, h.frame.gain)
        assertEquals(FadeMark.OUT, h.lastMark)
    }

    @Test
    fun `ease in out at quarter yields eighth gain`() {
        val h = host()
        configure(h, ease = FadeEase.EASE_IN_OUT)
        h.dispatch(FadeEvent.Probe(progress = 250, nowMs = 0L))
        assertEquals(125, h.frame.gain)
        assertEquals(FadeMark.INOUT, h.lastMark)
    }

    @Test
    fun `ease in out at three quarter yields seven eighth gain`() {
        val h = host()
        configure(h, ease = FadeEase.EASE_IN_OUT)
        h.dispatch(FadeEvent.Probe(progress = 750, nowMs = 0L))
        assertEquals(875, h.frame.gain)
    }

    @Test
    fun `negative progress clamps to zero and degrades`() {
        val h = host()
        configure(h)
        h.dispatch(FadeEvent.Probe(progress = -40, nowMs = 0L))
        assertEquals(0, h.frame.gain)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(FadeMark.CLAMPED, h.lastMark)
        assertEquals(FadeStage.Degraded, h.stage)
    }

    @Test
    fun `progress above thousand clamps to full gain`() {
        val h = host()
        configure(h)
        h.dispatch(FadeEvent.Probe(progress = 1200, nowMs = 0L))
        assertEquals(1000, h.frame.gain)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(FadeStage.Degraded, h.stage)
    }

    @Test
    fun `invalid duration fails and counts invalid`() {
        val h = host()
        h.dispatch(FadeEvent.Configure(durationMs = 0L, ease = FadeEase.LINEAR))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(FadeMark.INVALID, h.lastMark)
        assertEquals(FadeStage.Failed, h.stage)
    }

    @Test
    fun `probe before configure stays empty`() {
        val h = host()
        h.dispatch(FadeEvent.Probe(progress = 500, nowMs = 0L))
        assertEquals(FadeMark.OFF, h.lastMark)
        assertEquals(FadeStage.Empty, h.stage)
    }

    @Test
    fun `reset clears configuration and restores empty`() {
        val h = host()
        configure(h)
        h.dispatch(FadeEvent.Reset)
        assertFalse(h.frame.configured)
        assertEquals(0, h.frame.gain)
        assertEquals(0L, h.frame.remainMs)
        assertEquals(FadeStage.Empty, h.stage)
    }
}
