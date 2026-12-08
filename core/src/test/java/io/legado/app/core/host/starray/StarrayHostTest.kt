package io.legado.app.core.host.starray

import io.legado.app.core.host.starray.StarrayEvent
import io.legado.app.core.host.starray.StarrayHost
import io.legado.app.core.host.starray.StarrayMark
import io.legado.app.core.host.starray.StarrayStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 射线宿主单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class StarrayHostTest {

    @Test
    fun `fresh host starts empty with zero strokes`() {
        val h = StarrayHost()
        assertEquals(StarrayStage.Empty, h.stage)
        assertTrue(h.state.strokes.isEmpty())
        assertEquals(0, h.stats.eventTotal)
        assertEquals(StarrayMark.PLAIN, h.lastMark)
    }

    @Test
    fun `normal ray set yields eight strokes ready`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = 8, radius = 100, penWidth = 10, nowMs = 1000L))
        assertEquals(StarrayStage.Ready, h.stage)
        assertEquals(8, h.state.strokes.size)
        assertEquals(12, h.state.stepLen)
        assertFalse(h.state.blurred)
        assertEquals(10, h.state.suggestedPen)
    }

    @Test
    fun `first ray at zero degrees`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = 8, radius = 100, penWidth = 10, nowMs = 1000L))
        val s = h.state.strokes[0]
        assertEquals(0, s.angleDeg)
        assertEquals(12, s.stepLen)
        assertEquals(10, s.penWidth)
        assertFalse(s.blurred)
    }

    @Test
    fun `wide pen over quarter radius blurs`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = 8, radius = 100, penWidth = 30, nowMs = 1000L))
        assertTrue(h.state.blurred)
        assertEquals(25, h.state.suggestedPen)
        assertEquals(8, h.stats.blurredCount)
    }

    @Test
    fun `step length divides radius by rays`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = 4, radius = 100, penWidth = 10, nowMs = 1000L))
        assertEquals(25, h.state.stepLen)
        assertEquals(25, h.state.strokes[0].stepLen)
    }

    @Test
    fun `rays above max clamp to sixty four`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = 100, radius = 100, penWidth = 10, nowMs = 1000L))
        assertEquals(64, h.state.spec.rays)
        assertEquals(64, h.state.strokes.size)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(StarrayStage.Degraded, h.stage)
    }

    @Test
    fun `rays below min clamp to one`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = 0, radius = 100, penWidth = 10, nowMs = 1000L))
        assertEquals(1, h.state.spec.rays)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `radius below min clamp to eight`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = 8, radius = 2, penWidth = 10, nowMs = 1000L))
        assertEquals(8, h.state.spec.radius)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `pen above max clamp to two hundred`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = 8, radius = 100, penWidth = 300, nowMs = 1000L))
        assertEquals(200, h.state.spec.penWidth)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative rays fail host`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = -1, radius = 100, penWidth = 10, nowMs = 1000L))
        assertEquals(StarrayStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative radius fail host`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = 8, radius = -5, penWidth = 10, nowMs = 1000L))
        assertEquals(StarrayStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative pen fail host`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = 8, radius = 100, penWidth = -1, nowMs = 1000L))
        assertEquals(StarrayStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `identical repeat event is idempotent`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = 6, radius = 120, penWidth = 12, nowMs = 1000L))
        h.dispatch(StarrayEvent.SetRay(rays = 6, radius = 120, penWidth = 12, nowMs = 1200L))
        assertEquals(StarrayMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(6, h.state.strokes.size)
    }

    @Test
    fun `suggested pen never exceeds quarter radius`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = 10, radius = 160, penWidth = 90, nowMs = 1000L))
        assertEquals(40, h.state.suggestedPen)
        assertTrue(h.state.suggestedPen <= 160 / 4)
    }

    @Test
    fun `ray total accumulates across two sets`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = 8, radius = 100, penWidth = 10, nowMs = 1000L))
        h.dispatch(StarrayEvent.SetRay(rays = 4, radius = 100, penWidth = 10, nowMs = 1200L))
        assertEquals(12, h.stats.rayTotal)
    }

    @Test
    fun `failed host rejects later rays`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = -1, radius = 100, penWidth = 10, nowMs = 1000L))
        h.dispatch(StarrayEvent.SetRay(rays = 8, radius = 100, penWidth = 10, nowMs = 1200L))
        assertEquals(StarrayStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty and clears strokes`() {
        val h = StarrayHost()
        h.dispatch(StarrayEvent.SetRay(rays = 5, radius = 100, penWidth = 10, nowMs = 1000L))
        h.dispatch(StarrayEvent.Reset)
        assertEquals(StarrayStage.Empty, h.stage)
        assertTrue(h.state.strokes.isEmpty())
        assertEquals(0, h.state.spec.rays)
        assertFalse(h.state.clamped)
    }
}
