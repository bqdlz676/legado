package io.legado.app.core.host.inkwashsky

import io.legado.app.core.host.inkwashsky.InkwashedSkyEvent
import io.legado.app.core.host.inkwashsky.InkwashedSkyHost
import io.legado.app.core.host.inkwashsky.InkwashedSkyMark
import io.legado.app.core.host.inkwashsky.InkwashedSkyStage
import io.legado.app.core.host.inkwashsky.InkwashedSkyStats
import io.legado.app.core.host.inkwashsky.SkyLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 水墨天幕状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkwashedSkyHostTest {

    private fun hostWithLayers(vararg layers: SkyLayer): InkwashedSkyHost {
        val h = InkwashedSkyHost()
        h.dispatch(InkwashedSkyEvent.DataReady(layers.toList()))
        return h
    }

    @Test
    fun `fresh host starts empty with zero phase and tint`() {
        val h = InkwashedSkyHost()
        assertEquals(InkwashedSkyStage.Empty, h.stage)
        assertTrue(h.state.layers.isEmpty())
        assertEquals(0L, h.state.phaseMs)
        assertEquals(0f, h.state.tint, 1e-4f)
    }

    @Test
    fun `clean layers land ready`() {
        val h = hostWithLayers(SkyLayer(depth = 1, ink = 0.3f, speed = 1f))
        assertEquals(InkwashedSkyStage.Ready, h.stage)
        assertEquals(0, h.stats.dedupedCount)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `duplicate depth keeps first occurrence and counts deduped`() {
        val h = hostWithLayers(
            SkyLayer(depth = 1, ink = 0.3f, speed = 1f),
            SkyLayer(depth = 1, ink = 0.9f, speed = 1.5f),
            SkyLayer(depth = 2, ink = 0.5f, speed = 0.8f),
        )
        assertEquals(2, h.state.layers.size)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(0.3f, h.state.layers.first().ink, 1e-4f)
        assertEquals(InkwashedSkyMark.DEDUPED, h.lastMark)
    }

    @Test
    fun `ink clamps to zero one both sides`() {
        val h = hostWithLayers(
            SkyLayer(depth = 1, ink = 1.5f, speed = 1f),
            SkyLayer(depth = 2, ink = -0.2f, speed = 1f),
        )
        assertEquals(1f, h.state.layers[0].ink, 1e-4f)
        assertEquals(0f, h.state.layers[1].ink, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `speed clamps to zero two both sides`() {
        val h = hostWithLayers(
            SkyLayer(depth = 1, ink = 0.3f, speed = 3f),
            SkyLayer(depth = 2, ink = 0.3f, speed = -1f),
        )
        assertEquals(2f, h.state.layers[0].speed, 1e-4f)
        assertEquals(0f, h.state.layers[1].speed, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `advance accumulates phase`() {
        val h = hostWithLayers(SkyLayer(depth = 1, ink = 0.3f, speed = 1f))
        h.dispatch(InkwashedSkyEvent.Advance(1_500L))
        assertEquals(1_500L, h.state.phaseMs)
        assertEquals(InkwashedSkyMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.advancingCount)
    }

    @Test
    fun `advance wraps phase around sixty thousand`() {
        val h = hostWithLayers(SkyLayer(depth = 1, ink = 0.3f, speed = 1f))
        h.dispatch(InkwashedSkyEvent.Advance(59_000L))
        h.dispatch(InkwashedSkyEvent.Advance(2_000L))
        assertEquals(1_000L, h.state.phaseMs)
    }

    @Test
    fun `advance with non positive delta is rejected`() {
        val h = hostWithLayers(SkyLayer(depth = 1, ink = 0.3f, speed = 1f))
        h.dispatch(InkwashedSkyEvent.Advance(0L))
        h.dispatch(InkwashedSkyEvent.Advance(-500L))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(InkwashedSkyMark.REJECTED, h.lastMark)
        assertEquals(0L, h.state.phaseMs)
    }

    @Test
    fun `advance in empty state still moves phase and counts advancing`() {
        val h = InkwashedSkyHost()
        h.dispatch(InkwashedSkyEvent.Advance(800L))
        assertEquals(800L, h.state.phaseMs)
        assertEquals(1, h.stats.advancingCount)
        assertEquals(InkwashedSkyMark.ADVANCING, h.lastMark)
    }

    @Test
    fun `set tint clamps to zero one and counts clamped`() {
        val h = hostWithLayers(SkyLayer(depth = 1, ink = 0.3f, speed = 1f))
        h.dispatch(InkwashedSkyEvent.SetTint(1.4f))
        assertEquals(1f, h.state.tint, 1e-4f)
        h.dispatch(InkwashedSkyEvent.SetTint(-0.3f))
        assertEquals(0f, h.state.tint, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = hostWithLayers(SkyLayer(depth = 1, ink = 0.3f, speed = 1f))
        h.dispatch(InkwashedSkyEvent.Advance(1_000L))
        h.dispatch(InkwashedSkyEvent.SetTint(0.5f))
        h.dispatch(InkwashedSkyEvent.Reset)
        assertEquals(InkwashedSkyStage.Empty, h.stage)
        assertTrue(h.state.layers.isEmpty())
        assertEquals(0L, h.state.phaseMs)
        assertEquals(0f, h.state.tint, 1e-4f)
    }

    @Test
    fun `non finite layer enters failed with reason`() {
        val h = InkwashedSkyHost()
        h.dispatch(InkwashedSkyEvent.DataReady(listOf(SkyLayer(depth = 1, ink = Float.POSITIVE_INFINITY, speed = 1f))))
        assertEquals(InkwashedSkyStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `deduped or clamped batch lands degraded`() {
        val h = hostWithLayers(
            SkyLayer(depth = 1, ink = 1.5f, speed = 1f),
            SkyLayer(depth = 1, ink = 0.4f, speed = 1f),
        )
        assertEquals(InkwashedSkyStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithLayers(
            SkyLayer(depth = 1, ink = 0.3f, speed = 1f),
            SkyLayer(depth = 1, ink = 0.4f, speed = 1f),
        )
        h.dispatch(InkwashedSkyEvent.Advance(-1L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["dedupedCount"])
        assertEquals(1, snap["rejectedCount"])
        val emptySnap = InkwashedSkyStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
