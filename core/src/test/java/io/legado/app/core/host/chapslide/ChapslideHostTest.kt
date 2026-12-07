package io.legado.app.core.host.chapslide

import io.legado.app.core.host.chapslide.SlideDirection
import io.legado.app.core.host.chapslide.SlideEvent
import io.legado.app.core.host.chapslide.SlideMark
import io.legado.app.core.host.chapslide.SlideStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 章节平移过渡纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ChapslideHostTest {

    private fun host() = ChapslideHost()

    private fun configure(h: ChapslideHost, width: Int = 1000) {
        h.dispatch(SlideEvent.Configure(canvasWidth = width))
    }

    @Test
    fun `initial state empty with zero offsets`() {
        val h = host()
        assertEquals(0, h.frame.oldOffset)
        assertEquals(0, h.frame.newOffset)
        assertFalse(h.frame.configured)
        assertEquals(SlideStage.Empty, h.stage)
    }

    @Test
    fun `valid configure lands ready with new page off right edge`() {
        val h = host()
        configure(h)
        assertEquals(0, h.frame.oldOffset)
        assertEquals(-1000, h.frame.newOffset)
        assertEquals(SlideStage.Ready, h.stage)
    }

    @Test
    fun `forward at start keeps old still and new off right edge`() {
        val h = host()
        configure(h)
        h.dispatch(SlideEvent.Probe(progress = 0, direction = SlideDirection.FORWARD, nowMs = 0L))
        assertEquals(0, h.frame.oldOffset)
        assertEquals(-1000, h.frame.newOffset)
        assertEquals(1, h.stats.forwardCount)
        assertEquals(1, h.stats.edgeCount)
    }

    @Test
    fun `forward at half splits both pages to half offset`() {
        val h = host()
        configure(h)
        h.dispatch(SlideEvent.Probe(progress = 500, direction = SlideDirection.FORWARD, nowMs = 0L))
        assertEquals(-500, h.frame.oldOffset)
        assertEquals(-500, h.frame.newOffset)
        assertEquals(SlideMark.FORWARD, h.lastMark)
    }

    @Test
    fun `forward at end parks old off left and new at rest`() {
        val h = host()
        configure(h)
        h.dispatch(SlideEvent.Probe(progress = 1000, direction = SlideDirection.FORWARD, nowMs = 0L))
        assertEquals(-1000, h.frame.oldOffset)
        assertEquals(0, h.frame.newOffset)
        assertEquals(1, h.stats.edgeCount)
    }

    @Test
    fun `backward at start keeps old off right and new off left`() {
        val h = host()
        configure(h)
        h.dispatch(SlideEvent.Probe(progress = 0, direction = SlideDirection.BACKWARD, nowMs = 0L))
        assertEquals(1000, h.frame.oldOffset)
        assertEquals(-1000, h.frame.newOffset)
        assertEquals(1, h.stats.backwardCount)
    }

    @Test
    fun `backward at half splits both pages to half offset`() {
        val h = host()
        configure(h)
        h.dispatch(SlideEvent.Probe(progress = 500, direction = SlideDirection.BACKWARD, nowMs = 0L))
        assertEquals(500, h.frame.oldOffset)
        assertEquals(-500, h.frame.newOffset)
        assertEquals(SlideMark.BACKWARD, h.lastMark)
    }

    @Test
    fun `backward at end parks both pages at rest`() {
        val h = host()
        configure(h)
        h.dispatch(SlideEvent.Probe(progress = 1000, direction = SlideDirection.BACKWARD, nowMs = 0L))
        assertEquals(0, h.frame.oldOffset)
        assertEquals(0, h.frame.newOffset)
    }

    @Test
    fun `negative progress clamps to zero and degrades`() {
        val h = host()
        configure(h)
        h.dispatch(SlideEvent.Probe(progress = -10, direction = SlideDirection.FORWARD, nowMs = 0L))
        assertEquals(0, h.frame.progress)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(SlideMark.CLAMPED, h.lastMark)
        assertEquals(SlideStage.Degraded, h.stage)
    }

    @Test
    fun `progress above thousand clamps to full`() {
        val h = host()
        configure(h)
        h.dispatch(SlideEvent.Probe(progress = 1500, direction = SlideDirection.FORWARD, nowMs = 0L))
        assertEquals(1000, h.frame.progress)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(SlideStage.Degraded, h.stage)
    }

    @Test
    fun `invalid canvas width fails and counts invalid`() {
        val h = host()
        h.dispatch(SlideEvent.Configure(canvasWidth = 0))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(SlideMark.INVALID, h.lastMark)
        assertEquals(SlideStage.Failed, h.stage)
    }

    @Test
    fun `probe before configure stays empty`() {
        val h = host()
        h.dispatch(SlideEvent.Probe(progress = 500, direction = SlideDirection.FORWARD, nowMs = 0L))
        assertEquals(SlideMark.OFF, h.lastMark)
        assertEquals(SlideStage.Empty, h.stage)
    }

    @Test
    fun `reset clears configuration and restores empty`() {
        val h = host()
        configure(h)
        h.dispatch(SlideEvent.Reset)
        assertFalse(h.frame.configured)
        assertEquals(0, h.frame.oldOffset)
        assertEquals(0, h.frame.newOffset)
        assertEquals(SlideStage.Empty, h.stage)
    }
}
