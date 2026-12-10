package io.legado.app.core.host.inkmist

import io.legado.app.core.host.inkmist.InkmistEvent
import io.legado.app.core.host.inkmist.InkmistHost
import io.legado.app.core.host.inkmist.InkmistMark
import io.legado.app.core.host.inkmist.InkmistStage
import io.legado.app.core.host.inkmist.InkmistStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨雾状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkmistHostTest {

    @Test
    fun `fresh host starts empty with no layers and zero opacity`() {
        val h = InkmistHost()
        assertEquals(InkmistStage.Empty, h.stage)
        assertTrue(h.state.layers.isEmpty())
        assertEquals(0f, h.state.opacity, 1e-4f)
    }

    @Test
    fun `spawn one layer lands ready with matching opacity`() {
        val h = InkmistHost()
        h.dispatch(InkmistEvent.Spawn(0.2f, 1000L))
        assertEquals(InkmistStage.Ready, h.stage)
        assertEquals(1, h.state.layers.size)
        assertEquals(0.2f, h.state.opacity, 1e-4f)
        assertEquals(InkmistMark.PLAIN, h.lastMark)
    }

    @Test
    fun `density below zero and above thirty five clamp and count clamped`() {
        val h = InkmistHost()
        h.dispatch(InkmistEvent.Spawn(-0.2f, 1000L))
        h.dispatch(InkmistEvent.Spawn(0.9f, 1100L))
        assertEquals(0f, h.state.layers[0].density, 1e-4f)
        assertEquals(0.35f, h.state.layers[1].density, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkmistStage.Degraded, h.stage)
    }

    @Test
    fun `fourth spawn displaces the oldest layer and keeps three`() {
        val h = InkmistHost()
        h.dispatch(InkmistEvent.Spawn(0.1f, 1000L))
        h.dispatch(InkmistEvent.Spawn(0.1f, 2000L))
        h.dispatch(InkmistEvent.Spawn(0.1f, 3000L))
        h.dispatch(InkmistEvent.Spawn(0.1f, 4000L))
        assertEquals(3, h.state.layers.size)
        assertEquals(1, h.stats.displacedCount)
        assertTrue(h.state.layers.none { layer -> layer.bornMs == 1000L })
        assertTrue(h.state.layers.any { layer -> layer.bornMs == 4000L })
        assertEquals(InkmistMark.DISPLACED, h.lastMark)
    }

    @Test
    fun `fade removes layers older than four hundred millis and counts expired`() {
        val h = InkmistHost()
        h.dispatch(InkmistEvent.Spawn(0.2f, 0L))
        h.dispatch(InkmistEvent.Spawn(0.2f, 300L))
        h.dispatch(InkmistEvent.Fade(500L))
        assertEquals(1, h.state.layers.size)
        assertEquals(300L, h.state.layers[0].bornMs)
        assertEquals(1, h.stats.expiredCount)
        assertEquals(InkmistMark.EXPIRED, h.lastMark)
    }

    @Test
    fun `fade keeps layers within age window`() {
        val h = InkmistHost()
        h.dispatch(InkmistEvent.Spawn(0.2f, 1000L))
        h.dispatch(InkmistEvent.Spawn(0.2f, 1200L))
        h.dispatch(InkmistEvent.Fade(1300L))
        assertEquals(2, h.state.layers.size)
        assertEquals(0, h.stats.expiredCount)
        assertEquals(InkmistMark.PLAIN, h.lastMark)
    }

    @Test
    fun `fade before birth time is rejected and layers untouched`() {
        val h = InkmistHost()
        h.dispatch(InkmistEvent.Spawn(0.2f, 5000L))
        h.dispatch(InkmistEvent.Fade(4000L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.state.layers.size)
        assertEquals(InkmistMark.REJECTED, h.lastMark)
    }

    @Test
    fun `opacity sums densities and clamps to one`() {
        val h = InkmistHost()
        h.dispatch(InkmistEvent.Spawn(0.35f, 1000L))
        h.dispatch(InkmistEvent.Spawn(0.35f, 1100L))
        h.dispatch(InkmistEvent.Spawn(0.35f, 1200L))
        assertEquals(1.0f, h.state.opacity, 1e-4f)
        assertTrue(h.state.opacity >= 0f)
        assertTrue(h.state.opacity <= 1f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkmistHost()
        h.dispatch(InkmistEvent.Spawn(0.2f, 1000L))
        h.dispatch(InkmistEvent.Reset)
        assertEquals(InkmistStage.Empty, h.stage)
        assertTrue(h.state.layers.isEmpty())
        assertEquals(0f, h.state.opacity, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite density enters failed and later events are rejected`() {
        val h = InkmistHost()
        h.dispatch(InkmistEvent.Spawn(Float.NaN, 1000L))
        assertEquals(InkmistStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkmistEvent.Spawn(0.2f, 2000L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkmistMark.REJECTED, h.lastMark)
    }

    @Test
    fun `fade with no mist is accepted and stays empty`() {
        val h = InkmistHost()
        h.dispatch(InkmistEvent.Fade(1000L))
        assertEquals(InkmistStage.Empty, h.stage)
        assertEquals(1, h.stats.successCount)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkmistHost()
        h.dispatch(InkmistEvent.Spawn(0.1f, 1000L))
        h.dispatch(InkmistEvent.Spawn(0.1f, 2000L))
        h.dispatch(InkmistEvent.Spawn(0.1f, 3000L))
        h.dispatch(InkmistEvent.Spawn(0.1f, 4000L))
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["displacedCount"])
        val emptySnap = InkmistStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertEquals(0, InkmistStats.Empty.eventTotal)
    }

    @Test
    fun `failed reason names density field`() {
        val h = InkmistHost()
        h.dispatch(InkmistEvent.Spawn(Float.NaN, 1000L))
        assertTrue(h.reason!!.contains("密度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkmistHost()
        h.dispatch(InkmistEvent.Spawn(Float.POSITIVE_INFINITY, 1000L))
        h.dispatch(InkmistEvent.Reset)
        assertEquals(InkmistStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkmistMark.PLAIN, h.lastMark)
    }
}
