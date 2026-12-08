package io.legado.app.core.host.inkvarnish

import io.legado.app.core.host.inkvarnish.InkvarnishEvent
import io.legado.app.core.host.inkvarnish.InkvarnishHost
import io.legado.app.core.host.inkvarnish.InkvarnishMark
import io.legado.app.core.host.inkvarnish.InkvarnishStage
import io.legado.app.core.host.inkvarnish.InkvarnishStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨漆层状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkvarnishHostTest {

    @Test
    fun `fresh host is empty with zero gloss`() {
        val h = InkvarnishHost()
        assertEquals(InkvarnishStage.Empty, h.stage)
        assertEquals(0f, h.state.gloss, 1e-6f)
        assertFalse(h.state.exposed)
    }

    @Test
    fun `set normal layers lands ready`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(3))
        assertEquals(InkvarnishStage.Ready, h.stage)
        assertEquals(3, h.state.spec.layers)
    }

    @Test
    fun `layers below one clamps to one`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(0))
        assertEquals(1, h.state.spec.layers)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkvarnishMark.CLAMPED, h.lastMark)
        assertEquals(InkvarnishStage.Degraded, h.stage)
    }

    @Test
    fun `layers above seven clamps to seven`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(9))
        assertEquals(7, h.state.spec.layers)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `wear below zero clamps to zero`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(3))
        h.dispatch(InkvarnishEvent.SetWear(-0.2f))
        assertEquals(0f, h.state.spec.wear, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `wear above one clamps to one`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(3))
        h.dispatch(InkvarnishEvent.SetWear(1.4f))
        assertEquals(1f, h.state.spec.wear, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `wear above zero point seventy five exposes the base`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(3))
        h.dispatch(InkvarnishEvent.SetWear(0.8f))
        assertTrue(h.state.exposed)
        assertEquals(1, h.stats.exposedCount)
        assertEquals(InkvarnishMark.EXPOSED, h.lastMark)
        assertEquals(InkvarnishStage.Degraded, h.stage)
    }

    @Test
    fun `wear at zero point seventy five does not expose`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(3))
        h.dispatch(InkvarnishEvent.SetWear(0.75f))
        assertFalse(h.state.exposed)
    }

    @Test
    fun `gloss equals layers times zero point sixteen at zero wear`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(3))
        assertEquals(0.48f, h.state.gloss, 1e-6f)
    }

    @Test
    fun `six layers cap gloss at zero point nine`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(6))
        assertEquals(0.9f, h.state.gloss, 1e-6f)
    }

    @Test
    fun `wear halves the gloss`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(3))
        h.dispatch(InkvarnishEvent.SetWear(0.5f))
        assertEquals(0.24f, h.state.gloss, 1e-6f)
    }

    @Test
    fun `repeat same layers counts idempotent`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(3))
        h.dispatch(InkvarnishEvent.SetLayers(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkvarnishMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeat same wear counts idempotent`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(3))
        h.dispatch(InkvarnishEvent.SetWear(0.2f))
        h.dispatch(InkvarnishEvent.SetWear(0.2f))
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `non finite wear is rejected`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetWear(Float.NaN))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkvarnishMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset clears spec but keeps accumulated stats`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(4))
        h.dispatch(InkvarnishEvent.Reset)
        assertEquals(InkvarnishStage.Empty, h.stage)
        assertEquals(0, h.state.spec.layers)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = InkvarnishStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `infinite wear is rejected`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(3))
        h.dispatch(InkvarnishEvent.SetWear(Float.POSITIVE_INFINITY))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkvarnishMark.REJECTED, h.lastMark)
    }

    @Test
    fun `layer count at lower and upper bounds stay plain`() {
        val h = InkvarnishHost()
        h.dispatch(InkvarnishEvent.SetLayers(1))
        assertEquals(1, h.state.spec.layers)
        h.dispatch(InkvarnishEvent.SetLayers(7))
        assertEquals(7, h.state.spec.layers)
        assertEquals(0, h.stats.clampedCount)
    }
}
