package io.legado.app.core.host.thumbslide

import io.legado.app.core.host.thumbslide.SlideThumbEvent
import io.legado.app.core.host.thumbslide.SlideThumbMark
import io.legado.app.core.host.thumbslide.SlideThumbStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 进度条滑块位置纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏几何即变红。
 */
class ThumbslideHostTest {

    private fun host() = ThumbslideHost()

    private fun configure(h: ThumbslideHost, totalPages: Int = 10, trackLength: Int = 1000) {
        h.dispatch(SlideThumbEvent.Configure(totalPages = totalPages, trackLength = trackLength))
    }

    @Test
    fun `initial state empty with zero frame`() {
        val h = host()
        assertEquals(0, h.frame.centerX)
        assertEquals(0, h.frame.thumbWidth)
        assertFalse(h.frame.configured)
        assertEquals(SlideThumbStage.Empty, h.stage)
    }

    @Test
    fun `valid configure lands ready on first page`() {
        val h = host()
        configure(h)
        assertTrue(h.frame.configured)
        assertEquals(1, h.frame.page)
        assertEquals(0, h.frame.progress)
        assertEquals(SlideThumbStage.Ready, h.stage)
    }

    @Test
    fun `first page pastes left edge only`() {
        val h = host()
        configure(h)
        assertTrue(h.frame.pasteLeft)
        assertFalse(h.frame.pasteRight)
        assertEquals(SlideThumbMark.EDGE, h.lastMark)
        assertEquals(1, h.stats.edgeCount)
    }

    @Test
    fun `middle page centers at four forty nine with hundred width`() {
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Probe(page = 5, nowMs = 0L))
        assertEquals(100, h.frame.thumbWidth)
        assertEquals(449, h.frame.centerX)
        assertFalse(h.frame.pasteLeft)
        assertFalse(h.frame.pasteRight)
    }

    @Test
    fun `last page pastes right edge`() {
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Probe(page = 10, nowMs = 0L))
        assertEquals(1000, h.frame.progress)
        assertEquals(950, h.frame.centerX)
        assertTrue(h.frame.pasteRight)
        assertEquals(1, h.stats.edgeCount)
    }

    @Test
    fun `page below one clamps and degrades`() {
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Probe(page = -3, nowMs = 0L))
        assertEquals(1, h.frame.page)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(SlideThumbMark.CLAMPED, h.lastMark)
        assertEquals(SlideThumbStage.Degraded, h.stage)
    }

    @Test
    fun `page above total clamps to last page`() {
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Probe(page = 42, nowMs = 0L))
        assertEquals(10, h.frame.page)
        assertEquals(1000, h.frame.progress)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `zero total pages fails configure`() {
        val h = host()
        h.dispatch(SlideThumbEvent.Configure(totalPages = 0, trackLength = 1000))
        assertEquals(SlideThumbStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(SlideThumbMark.INVALID, h.lastMark)
    }

    @Test
    fun `zero track length fails configure`() {
        val h = host()
        h.dispatch(SlideThumbEvent.Configure(totalPages = 10, trackLength = 0))
        assertEquals(SlideThumbStage.Failed, h.stage)
        assertEquals("totalPages and trackLength must be positive", h.reason)
    }

    @Test
    fun `probe before configure stays off`() {
        val h = host()
        h.dispatch(SlideThumbEvent.Probe(page = 3, nowMs = 0L))
        assertEquals(SlideThumbMark.OFF, h.lastMark)
        assertFalse(h.frame.configured)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Reset)
        assertEquals(SlideThumbStage.Empty, h.stage)
        assertFalse(h.frame.configured)
        assertEquals(0, h.frame.centerX)
    }

    @Test
    fun `event total accumulates every dispatch`() {
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Probe(page = 2, nowMs = 0L))
        h.dispatch(SlideThumbEvent.Probe(page = 3, nowMs = 0L))
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.probeCount)
    }

    @Test
    fun `dense book clamps thumb width to minimum twenty four`() {
        val h = host()
        configure(h, totalPages = 100, trackLength = 1000)
        assertEquals(24, h.frame.thumbWidth)
    }

    @Test
    fun `single page book spans whole track and pastes both sides`() {
        val h = host()
        configure(h, totalPages = 1, trackLength = 300)
        assertEquals(300, h.frame.thumbWidth)
        assertEquals(150, h.frame.centerX)
        assertTrue(h.frame.pasteLeft)
        assertTrue(h.frame.pasteRight)
    }

    @Test
    fun `sixth page maps to five fifty five permille`() {
        val h = host()
        configure(h)
        h.dispatch(SlideThumbEvent.Probe(page = 6, nowMs = 0L))
        assertEquals(555, h.frame.progress)
        assertEquals(549, h.frame.centerX)
    }

    @Test
    fun `snapshot exposes five stable keys`() {
        val h = host()
        configure(h)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["probeCount"])
        assertEquals(1, snap["edgeCount"])
    }
}
