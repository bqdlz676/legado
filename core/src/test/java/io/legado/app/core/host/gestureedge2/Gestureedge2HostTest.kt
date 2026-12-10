package io.legado.app.core.host.gestureedge2

import io.legado.app.core.host.gestureedge2.Edge2Event
import io.legado.app.core.host.gestureedge2.Edge2Mark
import io.legado.app.core.host.gestureedge2.Edge2Side
import io.legado.app.core.host.gestureedge2.Edge2Stage
import io.legado.app.core.host.gestureedge2.Gestureedge2Host
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 边缘手势判定单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Gestureedge2HostTest {

    private fun host() = Gestureedge2Host()

    @Test
    fun `initial state is none and empty`() {
        val h = host()
        assertEquals(Edge2Side.NONE, h.state.side)
        assertFalse(h.state.hit)
        assertEquals(0, h.state.insetPx)
        assertEquals(0, h.state.dragRatio)
        assertEquals(Edge2Stage.Empty, h.stage)
    }

    @Test
    fun `left edge hit resolves left side`() {
        val h = host()
        h.handle(Edge2Event.Observe(4, 400, 100, 400, 1000, 800))
        assertEquals(Edge2Side.LEFT, h.state.side)
        assertTrue(h.state.hit)
        assertEquals(4, h.state.insetPx)
        assertEquals(Edge2Stage.Ready, h.stage)
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `right edge hit resolves right side`() {
        val h = host()
        h.handle(Edge2Event.Observe(995, 400, 900, 400, 1000, 800))
        assertEquals(Edge2Side.RIGHT, h.state.side)
        assertTrue(h.state.hit)
        assertEquals(4, h.state.insetPx)
    }

    @Test
    fun `top edge hit resolves top side`() {
        val h = host()
        h.handle(Edge2Event.Observe(500, 3, 500, 120, 1000, 800))
        assertEquals(Edge2Side.TOP, h.state.side)
        assertTrue(h.state.hit)
        assertEquals(3, h.state.insetPx)
    }

    @Test
    fun `bottom edge hit resolves bottom side`() {
        val h = host()
        h.handle(Edge2Event.Observe(500, 796, 500, 700, 1000, 800))
        assertEquals(Edge2Side.BOTTOM, h.state.side)
        assertTrue(h.state.hit)
        assertEquals(3, h.state.insetPx)
    }

    @Test
    fun `interior point is near miss and degraded`() {
        val h = host()
        h.handle(Edge2Event.Observe(200, 400, 260, 400, 1000, 800))
        assertFalse(h.state.hit)
        assertEquals(Edge2Side.LEFT, h.state.side)
        assertEquals(200, h.state.insetPx)
        assertEquals(Edge2Mark.NEAR_MISS, h.lastMark)
        assertEquals(Edge2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `drag ratio along left normal is one decimal ratio`() {
        val h = host()
        h.handle(Edge2Event.Observe(2, 400, 202, 400, 1000, 800))
        assertEquals(Edge2Side.LEFT, h.state.side)
        assertEquals(200, h.state.dragRatio)
    }

    @Test
    fun `drag ratio is clamped to one thousand`() {
        val h = host()
        h.handle(Edge2Event.Observe(2, 400, 2000, 400, 1000, 800))
        assertEquals(1000, h.state.dragRatio)
    }

    @Test
    fun `inset exactly threshold still hits`() {
        val h = host()
        h.handle(Edge2Event.Observe(24, 400, 80, 400, 1000, 800))
        assertTrue(h.state.hit)
        assertEquals(24, h.state.insetPx)
    }

    @Test
    fun `zero canvas width fails as invalid`() {
        val h = host()
        h.handle(Edge2Event.Observe(4, 400, 100, 400, 0, 800))
        assertEquals(Edge2Stage.Failed, h.stage)
        assertEquals(Edge2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `start coordinate outside canvas fails as invalid`() {
        val h = host()
        h.handle(Edge2Event.Observe(-3, 400, 100, 400, 1000, 800))
        assertEquals(Edge2Stage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears snapshot but keeps totals`() {
        val h = host()
        h.handle(Edge2Event.Observe(4, 400, 100, 400, 1000, 800))
        h.handle(Edge2Event.Reset)
        assertEquals(Edge2Stage.Empty, h.stage)
        assertEquals(Edge2Side.NONE, h.state.side)
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `negative configuration is ignored and defaults stand`() {
        val h = host()
        h.configure(-6)
        h.handle(Edge2Event.Observe(24, 400, 80, 400, 1000, 800))
        assertTrue(h.state.hit)
        assertEquals(Edge2Stage.Ready, h.stage)
    }

    @Test
    fun `反向拖拽折算零阈值外一点近距错过`() {
        val h = host()
        h.handle(Edge2Event.Observe(2, 400, 0, 400, 1000, 800))
        assertEquals(0, h.state.dragRatio)

        h.handle(Edge2Event.Observe(25, 400, 80, 400, 1000, 800))
        assertFalse(h.state.hit)
        assertEquals(25, h.state.insetPx)
        assertEquals(Edge2Mark.NEAR_MISS, h.lastMark)
    }

    @Test
    fun `综合批次命中近距错过非法分项计数回查`() {
        val h = host()
        h.handle(Edge2Event.Observe(4, 400, 100, 400, 1000, 800))
        h.handle(Edge2Event.Observe(200, 400, 260, 400, 1000, 800))
        h.handle(Edge2Event.Observe(4, 400, 100, 400, 0, 800))
        val s = h.stats
        assertEquals(3, s.eventTotal)
        assertEquals(1, s.finishedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.deferredCount)
        assertEquals(0, s.placeholderCount)
    }
}
