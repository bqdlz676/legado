package io.legado.app.core.host.dictlayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 浮层定位单测：逐条对照派单判据，断言均为具体值——改坏定位行为即变红。
 */
class DictlayerHostTest {

    private fun host() = DictlayerHost()

    private fun rect(left: Int, top: Int, right: Int, bottom: Int) =
        SelRect(left = left, top = top, right = right, bottom = bottom)

    @Test
    fun `below placement anchors under selection by default`() {
        val h = host()
        val r = h.place(rect(100, 50, 160, 80), 400, 800, 200, 120)
        assertEquals(LayerOrientation.Below, r.anchor.orientation)
        assertEquals(88, r.anchor.y)
        assertFalse(r.anchor.flipped)
        assertEquals(LayerMark.OK, r.mark)
    }

    @Test
    fun `anchor x centers over selection`() {
        val h = host()
        val r = h.place(rect(100, 50, 160, 80), 400, 800, 200, 120)
        assertEquals(30, r.anchor.x)
    }

    @Test
    fun `flips above when below space insufficient`() {
        val h = host()
        val r = h.place(rect(100, 700, 160, 760), 400, 800, 200, 120)
        assertEquals(LayerOrientation.Above, r.anchor.orientation)
        assertTrue(r.anchor.flipped)
        assertEquals(LayerMark.FLIPPED, r.mark)
        assertEquals(572, r.anchor.y)
    }

    @Test
    fun `x clamps left when selection near left edge`() {
        val h = host()
        val r = h.place(rect(0, 50, 20, 80), 400, 800, 200, 120)
        assertEquals(0, r.anchor.x)
        assertEquals(LayerMark.CLAMPED, r.mark)
    }

    @Test
    fun `x clamps right when selection near right edge`() {
        val h = host()
        val r = h.place(rect(380, 50, 400, 80), 400, 800, 200, 120)
        assertEquals(200, r.anchor.x)
    }

    @Test
    fun `panel wider than screen pins x to zero`() {
        val h = host()
        val r = h.place(rect(100, 50, 160, 80), 200, 800, 300, 120)
        assertEquals(0, r.anchor.x)
    }

    @Test
    fun `panel taller than screen clamps y to zero`() {
        val h = host()
        val r = h.place(rect(100, 50, 160, 80), 400, 100, 200, 120)
        assertEquals(0, r.anchor.y)
        assertEquals(LayerStage.Degraded, h.stage())
    }

    @Test
    fun `invalid screen width returns failed placement`() {
        val h = host()
        val r = h.place(rect(100, 50, 160, 80), 0, 800, 200, 120)
        assertEquals(LayerMark.INVALID, r.mark)
        assertEquals(0, r.anchor.x)
        assertEquals(0, r.anchor.y)
        assertEquals(LayerStage.Failed, h.stage())
    }

    @Test
    fun `inverted rectangle rejected`() {
        val h = host()
        val r = h.place(rect(160, 80, 100, 50), 400, 800, 200, 120)
        assertEquals(LayerMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
    }

    @Test
    fun `rectangle out of screen rejected`() {
        val h = host()
        val r = h.place(rect(100, 50, 420, 80), 400, 800, 200, 120)
        assertEquals(LayerMark.INVALID, r.mark)
    }

    @Test
    fun `invalid panel width rejected`() {
        val h = host()
        val r = h.place(rect(100, 50, 160, 80), 400, 800, 0, 120)
        assertEquals(LayerMark.INVALID, r.mark)
        assertEquals(1L, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.place(rect(100, 50, 160, 80), 400, 800, 200, 120)
        h.accept(LayerEvent.Reset)
        assertEquals(LayerStage.Empty, h.stage())
    }

    @Test
    fun `stats record below placement counts`() {
        val h = host()
        h.place(rect(100, 50, 160, 80), 400, 800, 200, 120)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["placements"])
        assertEquals(1L, snap["below"])
        assertEquals(0L, snap["above"])
        assertEquals(0L, snap["flips"])
    }

    @Test
    fun `stats record flip and above counts`() {
        val h = host()
        h.place(rect(100, 700, 160, 760), 400, 800, 200, 120)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["flips"])
        assertEquals(1L, snap["above"])
        assertEquals(0L, snap["below"])
    }

    @Test
    fun `clean below placement is ready stage`() {
        val h = host()
        h.place(rect(100, 50, 160, 80), 400, 800, 200, 120)
        assertEquals(LayerStage.Ready, h.stage())
    }

    @Test
    fun `reset retains cumulative placement and invalid counters`() {
        val h = host()
        h.place(rect(100, 50, 160, 80), 400, 800, 200, 120)
        h.place(rect(100, 50, 160, 80), 0, 800, 200, 120)
        h.accept(LayerEvent.Reset)
        assertEquals(2L, h.stats().snapshot()["placements"])
        assertEquals(1L, h.stats().snapshot()["invalid"])
        assertEquals(LayerStage.Empty, h.stage())
    }

    @Test
    fun `validate reasons height panel origin out of screen`() {
        val h = host()
        assertTrue(h.place(rect(100, 50, 160, 80), 400, 0, 200, 120).reason.isNotEmpty())
        assertTrue(h.place(rect(100, 50, 160, 80), 400, 800, 200, 0).reason.isNotEmpty())
        assertTrue(h.place(rect(-1, 50, 20, 80), 400, 800, 200, 120).reason.isNotEmpty())
        assertTrue(h.place(rect(100, 50, 420, 80), 400, 800, 200, 120).reason.isNotEmpty())
    }

    @Test
    fun `stats clamped count and empty baseline zero`() {
        val h = host()
        h.place(rect(0, 50, 20, 80), 400, 800, 200, 120)
        assertEquals(1L, h.stats().snapshot()["clamped"])
        assertTrue(DictlayerStats.Empty.snapshot().values.all { it == 0L })
    }

    @Test
    fun `fresh host empty stage and state ok mark`() {
        val h = host()
        assertEquals(LayerStage.Empty, h.stage())
        assertEquals(LayerMark.OK, h.state().mark)
    }
}
