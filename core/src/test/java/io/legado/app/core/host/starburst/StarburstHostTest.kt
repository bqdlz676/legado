package io.legado.app.core.host.starburst

import io.legado.app.core.host.starburst.StarburstEvent
import io.legado.app.core.host.starburst.StarburstHost
import io.legado.app.core.host.starburst.StarburstMark
import io.legado.app.core.host.starburst.StarburstStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 角芒宿主单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class StarburstHostTest {

    @Test
    fun `fresh host starts empty with zero vertices`() {
        val h = StarburstHost()
        assertEquals(StarburstStage.Empty, h.stage)
        assertTrue(h.state.vertices.isEmpty())
        assertEquals(0, h.stats.eventTotal)
        assertEquals(StarburstMark.PLAIN, h.lastMark)
    }

    @Test
    fun `normal burst yields eight even vertices ready`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 8, radius = 100, nowMs = 1000L))
        assertEquals(StarburstStage.Ready, h.stage)
        assertEquals(8, h.state.vertices.size)
        assertEquals(45, h.state.spikeWidthDeg)
        assertFalse(h.state.trimNeeded)
    }

    @Test
    fun `first vertex at zero degrees sits on x axis`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 8, radius = 100, nowMs = 1000L))
        val v = h.state.vertices[0]
        assertEquals(0, v.angleDeg)
        assertEquals(100, v.x)
        assertEquals(0, v.y)
    }

    @Test
    fun `second vertex at forty five degrees splits evenly`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 8, radius = 100, nowMs = 1000L))
        val v = h.state.vertices[1]
        assertEquals(45, v.angleDeg)
        assertEquals(70, v.x)
        assertEquals(70, v.y)
    }

    @Test
    fun `third vertex at ninety degrees sits on y axis`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 8, radius = 100, nowMs = 1000L))
        val v = h.state.vertices[2]
        assertEquals(90, v.angleDeg)
        assertEquals(0, v.x)
        assertEquals(100, v.y)
    }

    @Test
    fun `twenty four spikes do not need trim`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 24, radius = 100, nowMs = 1000L))
        assertFalse(h.state.trimNeeded)
        assertEquals(15, h.state.spikeWidthDeg)
    }

    @Test
    fun `twenty five spikes need trim`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 25, radius = 100, nowMs = 1000L))
        assertTrue(h.state.trimNeeded)
    }

    @Test
    fun `spikes above max clamp to thirty two`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 100, radius = 100, nowMs = 1000L))
        assertEquals(32, h.state.spec.spikes)
        assertEquals(32, h.state.vertices.size)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(StarburstStage.Degraded, h.stage)
    }

    @Test
    fun `spikes below min clamp to three`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 2, radius = 100, nowMs = 1000L))
        assertEquals(3, h.state.spec.spikes)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `radius above max clamp to two thousand`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 8, radius = 3000, nowMs = 1000L))
        assertEquals(2000, h.state.spec.radius)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `radius below min clamp to eight`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 8, radius = 2, nowMs = 1000L))
        assertEquals(8, h.state.spec.radius)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative spikes fail host`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = -1, radius = 100, nowMs = 1000L))
        assertEquals(StarburstStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative radius fail host`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 8, radius = -5, nowMs = 1000L))
        assertEquals(StarburstStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `identical repeat event is idempotent`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 6, radius = 120, nowMs = 1000L))
        h.dispatch(StarburstEvent.SetBurst(spikes = 6, radius = 120, nowMs = 1200L))
        assertEquals(StarburstMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(6, h.state.vertices.size)
    }

    @Test
    fun `every vertex stays within radius box`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 12, radius = 150, nowMs = 1000L))
        h.state.vertices.forEach { v ->
            assertTrue(Math.abs(v.x) <= 150)
            assertTrue(Math.abs(v.y) <= 150)
        }
    }

    @Test
    fun `angles follow even division table`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 8, radius = 100, nowMs = 1000L))
        h.state.vertices.forEach { v ->
            assertEquals((v.index * 360) / 8, v.angleDeg)
        }
    }

    @Test
    fun `failed host rejects later bursts`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = -1, radius = 100, nowMs = 1000L))
        h.dispatch(StarburstEvent.SetBurst(spikes = 8, radius = 100, nowMs = 1200L))
        assertEquals(StarburstStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `vertex total accumulates across two bursts`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 8, radius = 100, nowMs = 1000L))
        h.dispatch(StarburstEvent.SetBurst(spikes = 5, radius = 100, nowMs = 1200L))
        assertEquals(13, h.stats.vertexTotal)
    }

    @Test
    fun `reset returns to empty and clears vertices`() {
        val h = StarburstHost()
        h.dispatch(StarburstEvent.SetBurst(spikes = 5, radius = 100, nowMs = 1000L))
        h.dispatch(StarburstEvent.Reset)
        assertEquals(StarburstStage.Empty, h.stage)
        assertTrue(h.state.vertices.isEmpty())
        assertEquals(0, h.state.spec.spikes)
        assertFalse(h.state.clamped)
    }
}
