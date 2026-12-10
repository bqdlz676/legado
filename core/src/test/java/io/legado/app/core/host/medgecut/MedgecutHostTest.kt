package io.legado.app.core.host.medgecut

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 切边工艺单测：逐条对照派单判据，断言切后尺寸、切次、废料宽与统计具体值。
 */
class MedgecutHostTest {

    private fun host() = MedgecutHost()

    @Test
    fun `straight cut keeps full page and four cuts`() {
        val h = host()
        val r = h.probe(800, 1200, CutStyle.Straight, 100L)
        assertEquals(MedgecutStage.Ready, h.stage())
        assertEquals(800, r.cutWidth)
        assertEquals(1200, r.cutHeight)
        assertEquals(4, r.cuts)
        assertEquals(0, r.wasteWidth)
        assertFalse(r.tooThin)
        assertEquals("ok", r.reason)
        assertEquals(100L, r.nowMs)
    }

    @Test
    fun `deckle cut trims eight pixels per side`() {
        val h = host()
        val r = h.probe(800, 1200, CutStyle.Deckle, 10L)
        assertEquals(MedgecutStage.Ready, h.stage())
        assertEquals(784, r.cutWidth)
        assertEquals(1184, r.cutHeight)
        assertEquals(4, r.cuts)
        assertEquals(16, r.wasteWidth)
        assertEquals("ok", r.reason)
    }

    @Test
    fun `bevel cut trims twelve pixels per side and eight cuts`() {
        val h = host()
        val r = h.probe(800, 1200, CutStyle.Bevel, 10L)
        assertEquals(MedgecutStage.Ready, h.stage())
        assertEquals(776, r.cutWidth)
        assertEquals(1176, r.cutHeight)
        assertEquals(8, r.cuts)
        assertEquals(24, r.wasteWidth)
        assertEquals("ok", r.reason)
    }

    @Test
    fun `straight waste width is zero`() {
        val h = host()
        val r = h.probe(480, 720, CutStyle.Straight, 5L)
        assertEquals(0, r.wasteWidth)
        assertEquals(480, r.cutWidth)
        assertEquals(720, r.cutHeight)
    }

    @Test
    fun `deckle waste doubles per side allowance`() {
        val h = host()
        val r = h.probe(400, 600, CutStyle.Deckle, 7L)
        assertEquals(16, r.wasteWidth)
        assertEquals(384, r.cutWidth)
        assertEquals(584, r.cutHeight)
    }

    @Test
    fun `bevel cuts twice four edges`() {
        val h = host()
        val r = h.probe(400, 600, CutStyle.Bevel, 7L)
        assertEquals(8, r.cuts)
        assertEquals(24, r.wasteWidth)
        assertEquals(376, r.cutWidth)
    }

    @Test
    fun `zero page width reports empty zero page`() {
        val h = host()
        val r = h.probe(0, 1200, CutStyle.Deckle, 10L)
        assertEquals(MedgecutStage.Empty, h.stage())
        assertEquals("zeroPage", r.reason)
        assertEquals(0, r.cutWidth)
        assertEquals(0, r.cutHeight)
    }

    @Test
    fun `zero page height reports empty zero page`() {
        val h = host()
        val r = h.probe(800, 0, CutStyle.Bevel, 10L)
        assertEquals(MedgecutStage.Empty, h.stage())
        assertEquals("zeroPage", r.reason)
    }

    @Test
    fun `negative page width reports failed`() {
        val h = host()
        val r = h.probe(-1, 1200, CutStyle.Straight, 10L)
        assertEquals(MedgecutStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `negative page height reports failed`() {
        val h = host()
        val r = h.probe(800, -4, CutStyle.Deckle, 10L)
        assertEquals(MedgecutStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `deckle eats width degrades as overflow`() {
        val h = host()
        val r = h.probe(10, 400, CutStyle.Deckle, 10L)
        assertEquals(MedgecutStage.Degraded, h.stage())
        assertEquals(-6, r.cutWidth)
        assertTrue(r.tooThin)
        assertEquals("overflow", r.reason)
    }

    @Test
    fun `bevel eats height degrades as overflow`() {
        val h = host()
        val r = h.probe(400, 20, CutStyle.Bevel, 10L)
        assertEquals(MedgecutStage.Degraded, h.stage())
        assertEquals(-4, r.cutHeight)
        assertTrue(r.tooThin)
        assertEquals("overflow", r.reason)
    }

    @Test
    fun `deckle width exactly waste leaves zero cut width degraded`() {
        val h = host()
        val r = h.probe(16, 400, CutStyle.Deckle, 9L)
        assertEquals(MedgecutStage.Degraded, h.stage())
        assertEquals(0, r.cutWidth)
        assertEquals("overflow", r.reason)
    }

    @Test
    fun `stats count ready degraded empty failed`() {
        val h = host()
        h.probe(800, 1200, CutStyle.Straight, 1L)
        h.probe(10, 400, CutStyle.Deckle, 2L)
        h.probe(0, 1200, CutStyle.Bevel, 3L)
        h.probe(-1, 1200, CutStyle.Straight, 4L)
        val snap = h.stats().snapshot()
        assertEquals(4L, snap["events"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["empty"])
        assertEquals(1L, snap["failed"])
    }

    @Test
    fun `stats subtotal straight deckle bevel`() {
        val h = host()
        h.probe(800, 1200, CutStyle.Straight, 1L)
        h.probe(800, 1200, CutStyle.Deckle, 2L)
        h.probe(800, 1200, CutStyle.Bevel, 3L)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["straight"])
        assertEquals(1L, snap["deckle"])
        assertEquals(1L, snap["bevel"])
        assertEquals(0L, snap["overflow"])
        assertEquals(0L, snap["zeroPage"])
        assertEquals(0L, snap["negativeInput"])
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.probe(800, 1200, CutStyle.Straight, 100L)
        h.accept(MedgecutEvent.Reset)
        assertEquals(MedgecutStage.Empty, h.stage())
        assertEquals(0, h.state().cutWidth)
        assertEquals(0, h.state().cuts)
        assertEquals(0, h.state().wasteWidth)
    }

    @Test
    fun `accept probe event routes to probe`() {
        val h = host()
        val event = MedgecutEvent.Probe(800, 1200, CutStyle.Bevel, 7L)
        val r = h.accept(event)
        assertEquals(MedgecutStage.Ready, h.stage())
        assertEquals(776, r.cutWidth)
        assertEquals(7L, r.nowMs)
    }
}
