package io.legado.app.core.host.inkburst

import io.legado.app.core.host.inkburst.InkburstEvent
import io.legado.app.core.host.inkburst.InkburstHost
import io.legado.app.core.host.inkburst.InkburstMark
import io.legado.app.core.host.inkburst.InkburstStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨点爆发宿主单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkburstHostTest {

    @Test
    fun `fresh host starts empty with zero particles`() {
        val h = InkburstHost()
        assertEquals(InkburstStage.Empty, h.stage)
        assertTrue(h.state.particles.isEmpty())
        assertEquals(0, h.stats.eventTotal)
        assertEquals(InkburstMark.PLAIN, h.lastMark)
    }

    @Test
    fun `normal burst yields eight even particles ready`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 100, cy = 100, strength = 400, count = 8))
        assertEquals(InkburstStage.Ready, h.stage)
        assertEquals(8, h.state.particles.size)
        val first = h.state.particles[0]
        assertEquals(0, first.angleDeg)
        assertEquals(400, first.speed)
        assertEquals(400, first.vx)
        assertEquals(0, first.vy)
    }

    @Test
    fun `particle one at forty five degrees splits velocity`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 100, cy = 100, strength = 400, count = 8))
        val p = h.state.particles[1]
        assertEquals(45, p.angleDeg)
        assertEquals(288, p.speed)
        assertEquals(203, p.vx)
        assertEquals(203, p.vy)
    }

    @Test
    fun `particle two at ninety degrees goes straight down`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 100, cy = 100, strength = 400, count = 8))
        val p = h.state.particles[2]
        assertEquals(90, p.angleDeg)
        assertEquals(344, p.speed)
        assertEquals(0, p.vx)
        assertEquals(344, p.vy)
    }

    @Test
    fun `count above sixty four clamps to max`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 0, cy = 0, strength = 100, count = 100))
        assertEquals(64, h.state.spec.count)
        assertEquals(64, h.state.particles.size)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkburstStage.Degraded, h.stage)
    }

    @Test
    fun `count below one clamps to one`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 0, cy = 0, strength = 100, count = 0))
        assertEquals(1, h.state.spec.count)
        assertEquals(1, h.state.particles.size)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `strength above thousand clamps to max`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 0, cy = 0, strength = 2000, count = 4))
        assertEquals(1000, h.state.spec.strength)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkburstStage.Degraded, h.stage)
    }

    @Test
    fun `strength below one clamps to one`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 0, cy = 0, strength = -5, count = 4))
        assertEquals(1, h.state.spec.strength)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `center coordinate above soft max clamps back`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 9000, cy = -9000, strength = 100, count = 4))
        assertEquals(4096, h.state.spec.cx)
        assertEquals(-4096, h.state.spec.cy)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `coordinate beyond hard boundary fails host`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 300_000, cy = 0, strength = 100, count = 4))
        assertEquals(InkburstStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `identical repeat event is idempotent`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 10, cy = 20, strength = 300, count = 6))
        h.dispatch(InkburstEvent.SetBurst(cx = 10, cy = 20, strength = 300, count = 6))
        assertEquals(InkburstMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(6, h.state.particles.size)
    }

    @Test
    fun `every velocity component stays within speed magnitude`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 0, cy = 0, strength = 777, count = 12))
        h.state.particles.forEach { p ->
            assertTrue(Math.abs(p.vx) <= p.speed)
            assertTrue(Math.abs(p.vy) <= p.speed)
        }
    }

    @Test
    fun `angles follow even division table`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 0, cy = 0, strength = 200, count = 8))
        h.state.particles.forEach { p ->
            assertEquals((p.index * 360) / 8, p.angleDeg)
        }
    }

    @Test
    fun `failed host rejects later bursts`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 300_000, cy = 0, strength = 100, count = 4))
        h.dispatch(InkburstEvent.SetBurst(cx = 1, cy = 1, strength = 100, count = 4))
        assertEquals(InkburstStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty and clears particles`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 1, cy = 1, strength = 100, count = 5))
        h.dispatch(InkburstEvent.Reset)
        assertEquals(InkburstStage.Empty, h.stage)
        assertTrue(h.state.particles.isEmpty())
        assertEquals(0, h.state.spec.count)
        assertFalse(h.state.clamped)
    }

    @Test
    fun `failed reason names hard coordinate boundary`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 300_000, cy = 0, strength = 100, count = 4))
        assertTrue(h.reason.contains("硬边界"))
    }

    @Test
    fun `reset after failed clears reason and particles`() {
        val h = InkburstHost()
        h.dispatch(InkburstEvent.SetBurst(cx = 300_000, cy = 0, strength = 100, count = 4))
        h.dispatch(InkburstEvent.Reset)
        assertEquals(InkburstStage.Empty, h.stage)
        assertEquals("", h.reason)
        assertEquals(InkburstMark.PLAIN, h.lastMark)
        assertTrue(h.state.particles.isEmpty())
    }
}
