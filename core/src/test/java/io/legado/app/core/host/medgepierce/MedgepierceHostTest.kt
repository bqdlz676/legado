package io.legado.app.core.host.medgepierce

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 装订孔位单测：逐条对照派单判据，断言孔位坐标、孔间距、加孔标志与统计具体值。
 */
class MedgepierceHostTest {

    private fun host() = MedgepierceHost()

    @Test
    fun `two holes ready with top and bottom positions`() {
        val h = host()
        val r = h.probe(2, 1200, 800, 100L)
        assertEquals(MedgepierceStage.Ready, h.stage())
        assertEquals(listOf(20, 1180), r.positions)
        assertEquals(1160, r.spacing)
        assertEquals(400, r.perHoleWidth)
        assertTrue(r.needExtraHole)
        assertEquals("ok", r.reason)
        assertEquals(100L, r.nowMs)
    }

    @Test
    fun `three holes divide inner height evenly`() {
        val h = host()
        val r = h.probe(3, 1220, 600, 10L)
        assertEquals(MedgepierceStage.Ready, h.stage())
        assertEquals(listOf(20, 610, 1200), r.positions)
        assertEquals(590, r.spacing)
        assertEquals(200, r.perHoleWidth)
        assertTrue(r.needExtraHole)
    }

    @Test
    fun `single hole sits at vertical center with zero spacing`() {
        val h = host()
        val r = h.probe(1, 1200, 300, 10L)
        assertEquals(MedgepierceStage.Ready, h.stage())
        assertEquals(listOf(600), r.positions)
        assertEquals(0, r.spacing)
        assertEquals(300, r.perHoleWidth)
        assertTrue(r.needExtraHole)
    }

    @Test
    fun `single hole per hole width equals total width`() {
        val h = host()
        val r = h.probe(1, 640, 96, 5L)
        assertEquals(96, r.perHoleWidth)
        assertFalse(r.needExtraHole)
    }

    @Test
    fun `narrow total width needs no extra hole`() {
        val h = host()
        val r = h.probe(2, 1200, 200, 7L)
        assertEquals(MedgepierceStage.Ready, h.stage())
        assertEquals(100, r.perHoleWidth)
        assertFalse(r.needExtraHole)
    }

    @Test
    fun `boundary per hole width one hundred twenty needs no extra`() {
        val h = host()
        val r = h.probe(2, 1200, 240, 9L)
        assertEquals(120, r.perHoleWidth)
        assertFalse(r.needExtraHole)
    }

    @Test
    fun `per hole width one hundred twenty one needs extra`() {
        val h = host()
        val r = h.probe(2, 1200, 242, 9L)
        assertEquals(121, r.perHoleWidth)
        assertTrue(r.needExtraHole)
    }

    @Test
    fun `zero hole count reports empty zero`() {
        val h = host()
        val r = h.probe(0, 1200, 800, 10L)
        assertEquals(MedgepierceStage.Empty, h.stage())
        assertEquals("zero", r.reason)
        assertTrue(r.positions.isEmpty())
    }

    @Test
    fun `zero page height reports empty zero`() {
        val h = host()
        val r = h.probe(2, 0, 800, 10L)
        assertEquals(MedgepierceStage.Empty, h.stage())
        assertEquals("zero", r.reason)
    }

    @Test
    fun `zero total width reports empty zero`() {
        val h = host()
        val r = h.probe(2, 1200, 0, 10L)
        assertEquals(MedgepierceStage.Empty, h.stage())
        assertEquals("zero", r.reason)
    }

    @Test
    fun `negative hole count reports failed`() {
        val h = host()
        val r = h.probe(-1, 1200, 800, 10L)
        assertEquals(MedgepierceStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `negative page height reports failed`() {
        val h = host()
        val r = h.probe(2, -4, 800, 10L)
        assertEquals(MedgepierceStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `negative total width reports failed`() {
        val h = host()
        val r = h.probe(2, 1200, -7, 10L)
        assertEquals(MedgepierceStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `tight spacing degrades as overflow`() {
        val h = host()
        val r = h.probe(2, 30, 800, 10L)
        assertEquals(MedgepierceStage.Degraded, h.stage())
        assertEquals(-10, r.spacing)
        assertTrue(r.positions.isEmpty())
        assertEquals("overflow", r.reason)
    }

    @Test
    fun `positions count matches hole count`() {
        val h = host()
        val r = h.probe(4, 800, 400, 3L)
        assertEquals(4, r.positions.size)
        assertEquals(253, r.spacing)
        assertEquals(listOf(20, 273, 526, 779), r.positions)
    }

    @Test
    fun `stats count ready degraded empty failed`() {
        val h = host()
        h.probe(2, 1200, 800, 1L)
        h.probe(2, 30, 800, 2L)
        h.probe(0, 1200, 800, 3L)
        h.probe(-1, 1200, 800, 4L)
        val snap = h.stats().snapshot()
        assertEquals(4L, snap["events"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["empty"])
        assertEquals(1L, snap["failed"])
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.probe(2, 1200, 800, 100L)
        h.accept(MedgepierceEvent.Reset)
        assertEquals(MedgepierceStage.Empty, h.stage())
        assertEquals(0, h.state().spacing)
        assertEquals(0, h.state().perHoleWidth)
        assertTrue(h.state().positions.isEmpty())
    }

    @Test
    fun `accept probe event routes to probe`() {
        val h = host()
        val event = MedgepierceEvent.Probe(2, 1200, 200, 7L)
        val r = h.accept(event)
        assertEquals(MedgepierceStage.Ready, h.stage())
        assertEquals(100, r.perHoleWidth)
        assertEquals(7L, r.nowMs)
    }
}
