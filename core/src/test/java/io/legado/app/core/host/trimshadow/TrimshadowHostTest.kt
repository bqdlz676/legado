package io.legado.app.core.host.trimshadow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 裁边投影单测：断言分层偏移、总投影宽、描边标志与统计具体值。
 */
class TrimshadowHostTest {

    private fun host() = TrimshadowHost()

    @Test
    fun `ready three layers compute offsets and total projection`() {
        val h = host()
        val r = h.probe(8, 3, 100L)
        assertEquals(TrimShadowStage.Ready, h.stage())
        assertEquals(3, r.layers.size)
        assertEquals(ShadowLayer(1, 8, 8, 8), r.layers[0])
        assertEquals(ShadowLayer(2, 16, 16, 8), r.layers[1])
        assertEquals(ShadowLayer(3, 24, 24, 8), r.layers[2])
        assertEquals(32, r.totalProjection)
        assertFalse(r.strokeNeeded)
        assertEquals("ok", r.reason)
        assertEquals(100L, r.nowMs)
    }

    @Test
    fun `wide trim triggers second stroke`() {
        val h = host()
        val r = h.probe(12, 2, 10L)
        assertEquals(TrimShadowStage.Ready, h.stage())
        assertTrue(r.strokeNeeded)
        assertEquals(36, r.totalProjection)
    }

    @Test
    fun `many layers trigger second stroke`() {
        val h = host()
        val r = h.probe(4, 5, 10L)
        assertEquals(TrimShadowStage.Ready, h.stage())
        assertTrue(r.strokeNeeded)
        assertEquals(24, r.totalProjection)
        assertEquals(5, r.layers.size)
    }

    @Test
    fun `zero layers reports empty no layer`() {
        val h = host()
        val r = h.probe(8, 0, 10L)
        assertEquals(TrimShadowStage.Empty, h.stage())
        assertEquals("noLayer", r.reason)
        assertEquals(emptyList<ShadowLayer>(), r.layers)
        assertEquals(0, r.totalProjection)
    }

    @Test
    fun `negative trim reports failed`() {
        val h = host()
        val r = h.probe(-3, 2, 10L)
        assertEquals(TrimShadowStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `negative layer count reports failed`() {
        val h = host()
        val r = h.probe(8, -6, 10L)
        assertEquals(TrimShadowStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `layers beyond maximum clamp and mark overflow`() {
        val h = host()
        val r = h.probe(6, 12, 10L)
        assertEquals(TrimShadowStage.Degraded, h.stage())
        assertEquals("layerOverflow", r.reason)
        assertEquals(8, r.layers.size)
        assertEquals(54, r.totalProjection)
        assertEquals(ShadowLayer(8, 48, 48, 6), r.layers[7])
    }

    @Test
    fun `layer count at maximum stays ready`() {
        val h = host()
        val r = h.probe(4, 8, 10L)
        assertEquals(TrimShadowStage.Ready, h.stage())
        assertEquals(8, r.layers.size)
        assertTrue(r.strokeNeeded)
        assertEquals(36, r.totalProjection)
    }

    @Test
    fun `first layer offset equals trim`() {
        val h = host()
        val r = h.probe(7, 4, 5L)
        assertEquals(7, r.layers[0].offsetX)
        assertEquals(7, r.layers[0].offsetY)
        assertEquals(7, r.layers[0].spread)
    }

    @Test
    fun `last layer offset equals trim times count`() {
        val h = host()
        val r = h.probe(7, 4, 5L)
        assertEquals(28, r.layers[3].offsetX)
        assertEquals(28, r.layers[3].offsetY)
        assertEquals(35, r.totalProjection)
    }

    @Test
    fun `stats count ready degraded empty failed`() {
        val h = host()
        h.probe(8, 3, 1L)
        h.probe(6, 12, 2L)
        h.probe(8, 0, 3L)
        h.probe(-3, 2, 4L)
        val snap = h.stats().snapshot()
        assertEquals(4, snap["events"])
        assertEquals(1, snap["ready"])
        assertEquals(1, snap["degraded"])
        assertEquals(1, snap["empty"])
        assertEquals(1, snap["failed"])
    }

    @Test
    fun `stats subtotal stroked overflow negative input no layer`() {
        val h = host()
        h.probe(12, 2, 1L)
        h.probe(6, 12, 2L)
        h.probe(-3, 2, 3L)
        h.probe(8, 0, 4L)
        val snap = h.stats().snapshot()
        assertEquals(1, snap["stroked"])
        assertEquals(1, snap["layerOverflow"])
        assertEquals(1, snap["negativeInput"])
        assertEquals(1, snap["noLayer"])
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.probe(8, 3, 100L)
        h.accept(TrimShadowEvent.Reset)
        assertEquals(TrimShadowStage.Empty, h.stage())
        assertEquals("", h.state().reason)
        assertEquals(0, h.state().totalProjection)
    }

    @Test
    fun `accept probe event routes to probe`() {
        val h = host()
        val event = TrimShadowEvent.Probe(8, 3, 7L)
        val r = h.accept(event)
        assertEquals(TrimShadowStage.Ready, h.stage())
        assertEquals("ok", r.reason)
        assertEquals(7L, r.nowMs)
    }

    @Test
    fun `zero trim ready keeps zero offsets`() {
        val h = host()
        val r = h.probe(0, 2, 9L)
        assertEquals(TrimShadowStage.Ready, h.stage())
        assertEquals(0, r.totalProjection)
        assertEquals(ShadowLayer(1, 0, 0, 0), r.layers[0])
        assertFalse(r.strokeNeeded)
    }
}
