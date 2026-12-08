package io.legado.app.core.host.gestureedge

import io.legado.app.core.host.gestureedge.GestureedgeHost
import io.legado.app.core.host.gestureedge.EdgeMark
import io.legado.app.core.host.gestureedge.EdgeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 边缘手势区判定单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class GestureedgeHostTest {

    private fun host() = GestureedgeHost()

    @Test
    fun `initial state not inside screen with empty stage`() {
        val h = host()
        assertFalse(h.state.insideScreen)
        assertFalse(h.state.inSystemReturn)
        assertEquals(EdgeStage.Empty, h.stage)
    }

    @Test
    fun `left edge counts as system return zone`() {
        val h = host()
        h.configure(screenWidth = 1080, screenHeight = 1920, edgeWidthPx = 24)
        h.probe(5, 100)
        assertTrue(h.state.inLeftEdge)
        assertTrue(h.state.inSystemReturn)
        assertTrue(h.state.readingConflict)
        assertEquals(EdgeMark.CONFLICT, h.lastMark)
    }

    @Test
    fun `right edge hits right strip but not return zone`() {
        val h = host()
        h.configure(screenWidth = 1080, screenHeight = 1920, edgeWidthPx = 24)
        h.probe(1075, 100)
        assertTrue(h.state.inRightEdge)
        assertFalse(h.state.inSystemReturn)
    }

    @Test
    fun `center probe hits no edge and settles ready`() {
        val h = host()
        h.configure(screenWidth = 1080, screenHeight = 1920, edgeWidthPx = 24)
        h.probe(500, 900)
        assertFalse(h.state.inLeftEdge)
        assertFalse(h.state.inRightEdge)
        assertFalse(h.state.readingConflict)
        assertEquals(EdgeMark.PLAIN, h.lastMark)
        assertEquals(EdgeStage.Ready, h.stage)
    }

    @Test
    fun `top edge hits top strip`() {
        val h = host()
        h.configure(screenWidth = 1080, screenHeight = 1920, edgeWidthPx = 24)
        h.probe(500, 10)
        assertTrue(h.state.inTopEdge)
        assertFalse(h.state.inLeftEdge)
    }

    @Test
    fun `bottom edge hits bottom strip`() {
        val h = host()
        h.configure(screenWidth = 1080, screenHeight = 1920, edgeWidthPx = 24)
        h.probe(500, 1915)
        assertTrue(h.state.inBottomEdge)
    }

    @Test
    fun `corner probe hits two edges at once`() {
        val h = host()
        h.configure(screenWidth = 1080, screenHeight = 1920, edgeWidthPx = 24)
        h.probe(5, 5)
        assertTrue(h.state.inLeftEdge)
        assertTrue(h.state.inTopEdge)
        assertFalse(h.state.inRightEdge)
    }

    @Test
    fun `boundary coordinate at edge width is outside strip`() {
        val h = host()
        h.configure(screenWidth = 1080, screenHeight = 1920, edgeWidthPx = 24)
        h.probe(24, 100)
        assertFalse(h.state.inLeftEdge)
        h.probe(23, 100)
        assertTrue(h.state.inLeftEdge)
    }

    @Test
    fun `probe before screen config is rejected`() {
        val h = host()
        h.probe(10, 10)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(EdgeMark.OUT_OF_SCREEN, h.lastMark)
        assertEquals(EdgeStage.Empty, h.stage)
    }

    @Test
    fun `negative coordinate is out of screen`() {
        val h = host()
        h.configure(screenWidth = 1080, screenHeight = 1920, edgeWidthPx = 24)
        h.probe(-1, 100)
        assertFalse(h.state.insideScreen)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(EdgeMark.OUT_OF_SCREEN, h.lastMark)
    }

    @Test
    fun `coordinate at width bound is out of screen`() {
        val h = host()
        h.configure(screenWidth = 1080, screenHeight = 1920, edgeWidthPx = 24)
        h.probe(1080, 100)
        assertFalse(h.state.insideScreen)
        assertEquals(EdgeMark.OUT_OF_SCREEN, h.lastMark)
    }

    @Test
    fun `zero screen width lands failed`() {
        val h = host()
        h.configure(screenWidth = 0, screenHeight = 1920, edgeWidthPx = 24)
        assertEquals(EdgeStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `edge width over half min side lands failed`() {
        val h = host()
        h.configure(screenWidth = 1080, screenHeight = 1920, edgeWidthPx = 600)
        assertEquals(EdgeStage.Failed, h.stage)
        assertEquals(EdgeMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset restores empty snapshot`() {
        val h = host()
        h.configure(screenWidth = 1080, screenHeight = 1920, edgeWidthPx = 24)
        h.probe(5, 5)
        h.dispatch(EdgeEvent.Reset)
        assertFalse(h.state.insideScreen)
        assertFalse(h.state.inSystemReturn)
        assertEquals(EdgeStage.Empty, h.stage)
    }

    @Test
    fun `snapshot keeps zero deferred and placeholder`() {
        val h = host()
        h.configure(screenWidth = 1080, screenHeight = 1920, edgeWidthPx = 24)
        h.probe(500, 900)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["deferredCount"])
        assertEquals(0, snap["placeholderCount"])
    }

    @Test
    fun `综合批次冲突常规越屏非法分项计数回查`() {
        val h = host()
        h.configure(1080, 1920, 24)
        h.probe(5, 100)
        h.probe(500, 900)
        h.probe(-1, 100)
        h.configure(0, 1920, 24)
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(1, s.finishedCount)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.clampedCount)
        assertEquals(0, s.deferredCount)
        assertEquals(0, s.placeholderCount)
        assertEquals(EdgeStage.Failed, h.stage)
    }

    @Test
    fun `缘宽等于短边一半仍合法右缘阈值含等号不命中`() {
        val h = host()
        h.configure(1080, 1920, 540)
        assertEquals(EdgeMark.PLAIN, h.lastMark)
        h.configure(1080, 1920, 24)
        h.probe(1056, 100)
        assertFalse(h.state.inRightEdge)
        h.probe(1057, 100)
        assertTrue(h.state.inRightEdge)
    }
}
