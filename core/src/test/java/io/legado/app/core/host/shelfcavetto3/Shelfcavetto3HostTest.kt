package io.legado.app.core.host.shelfcavetto3

import io.legado.app.core.host.shelfcavetto3.Shelfcavetto3Event
import io.legado.app.core.host.shelfcavetto3.Shelfcavetto3Host
import io.legado.app.core.host.shelfcavetto3.Shelfcavetto3Mark
import io.legado.app.core.host.shelfcavetto3.Shelfcavetto3Stage
import io.legado.app.core.host.shelfcavetto3.Shelfcavetto3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凹圆线脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Shelfcavetto3HostTest {

    @Test
    fun `fresh host starts empty with zero contour and not knife edge`() {
        val h = Shelfcavetto3Host()
        assertEquals(Shelfcavetto3Stage.Empty, h.stage)
        assertEquals(0f, h.state.contour, 1e-6f)
        assertFalse(h.state.knifeEdge)
    }

    @Test
    fun `set hollow lands ready with configured hollow`() {
        val h = Shelfcavetto3Host()
        h.dispatch(Shelfcavetto3Event.SetHollow(50))
        assertEquals(Shelfcavetto3Stage.Ready, h.stage)
        assertEquals(50, h.state.spec.hollowMm)
    }

    @Test
    fun `full hollow and full thickness computes full contour`() {
        val h = Shelfcavetto3Host()
        h.dispatch(Shelfcavetto3Event.SetHollow(90))
        h.dispatch(Shelfcavetto3Event.SetThickness(45))
        assertEquals(1f, h.state.contour, 1e-6f)
        assertEquals(Shelfcavetto3Stage.Ready, h.stage)
    }

    @Test
    fun `min hollow and min thickness computes low contour`() {
        val h = Shelfcavetto3Host()
        h.dispatch(Shelfcavetto3Event.SetHollow(10))
        h.dispatch(Shelfcavetto3Event.SetThickness(5))
        assertEquals(0.1111f, h.state.contour, 1e-3f)
    }

    @Test
    fun `mid values compute half contour`() {
        val h = Shelfcavetto3Host()
        h.dispatch(Shelfcavetto3Event.SetHollow(50))
        h.dispatch(Shelfcavetto3Event.SetThickness(25))
        assertEquals(0.5556f, h.state.contour, 1e-3f)
    }

    @Test
    fun `hollow below ten and above ninety both clamp`() {
        val h = Shelfcavetto3Host()
        h.dispatch(Shelfcavetto3Event.SetHollow(4))
        assertEquals(10, h.state.spec.hollowMm)
        h.dispatch(Shelfcavetto3Event.SetHollow(120))
        assertEquals(90, h.state.spec.hollowMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfcavetto3Stage.Degraded, h.stage)
    }

    @Test
    fun `thickness below five and above forty five both clamp`() {
        val h = Shelfcavetto3Host()
        h.dispatch(Shelfcavetto3Event.SetHollow(50))
        h.dispatch(Shelfcavetto3Event.SetThickness(2))
        assertEquals(5, h.state.spec.thicknessMm)
        h.dispatch(Shelfcavetto3Event.SetThickness(60))
        assertEquals(45, h.state.spec.thicknessMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `thin thickness below twelve marks knife edge and counts`() {
        val h = Shelfcavetto3Host()
        h.dispatch(Shelfcavetto3Event.SetHollow(50))
        h.dispatch(Shelfcavetto3Event.SetThickness(11))
        assertTrue(h.state.knifeEdge)
        assertEquals(1, h.stats.knifeEdgeCount)
        assertEquals(Shelfcavetto3Stage.Degraded, h.stage)
        assertEquals(Shelfcavetto3Mark.KNIFE_EDGE, h.lastMark)
    }

    @Test
    fun `hollow event keeps knife edge mark without double count`() {
        val h = Shelfcavetto3Host()
        h.dispatch(Shelfcavetto3Event.SetHollow(50))
        h.dispatch(Shelfcavetto3Event.SetThickness(11))
        assertTrue(h.state.knifeEdge)
        h.dispatch(Shelfcavetto3Event.SetHollow(60))
        assertTrue(h.state.knifeEdge)
        assertEquals(1, h.stats.knifeEdgeCount)
    }

    @Test
    fun `thickness at twelve stays not knife edge`() {
        val h = Shelfcavetto3Host()
        h.dispatch(Shelfcavetto3Event.SetHollow(50))
        h.dispatch(Shelfcavetto3Event.SetThickness(12))
        assertFalse(h.state.knifeEdge)
        assertEquals(0, h.stats.knifeEdgeCount)
    }

    @Test
    fun `repeated same hollow is idempotent`() {
        val h = Shelfcavetto3Host()
        h.dispatch(Shelfcavetto3Event.SetHollow(50))
        h.dispatch(Shelfcavetto3Event.SetThickness(25))
        h.dispatch(Shelfcavetto3Event.SetHollow(50))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfcavetto3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(50, h.state.spec.hollowMm)
    }

    @Test
    fun `repeated same thickness is idempotent`() {
        val h = Shelfcavetto3Host()
        h.dispatch(Shelfcavetto3Event.SetHollow(50))
        h.dispatch(Shelfcavetto3Event.SetThickness(25))
        h.dispatch(Shelfcavetto3Event.SetThickness(25))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(25, h.state.spec.thicknessMm)
    }

    @Test
    fun `thickness before hollow is rejected and stays empty`() {
        val h = Shelfcavetto3Host()
        h.dispatch(Shelfcavetto3Event.SetThickness(25))
        assertEquals(Shelfcavetto3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfcavetto3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Shelfcavetto3Host()
        h.dispatch(Shelfcavetto3Event.SetHollow(4))
        h.dispatch(Shelfcavetto3Event.SetThickness(60))
        h.dispatch(Shelfcavetto3Event.Reset)
        assertEquals(Shelfcavetto3Stage.Empty, h.stage)
        assertEquals(10, h.state.spec.hollowMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Shelfcavetto3Host()
        h.dispatch(Shelfcavetto3Event.SetHollow(4))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Shelfcavetto3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
