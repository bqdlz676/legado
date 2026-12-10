package io.legado.app.core.host.insertslot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 槽位容限单测：逐条对照派单判据，断言容量、均摊槽厚、溢出数与抽出索引具体值。
 */
class InsertslotHostTest {

    private fun host() = InsertslotHost()

    @Test
    fun `request within capacity reports ready and fits`() {
        val h = host()
        val r = h.plan(3, 30, 6, 100L)
        assertEquals(3, r.requested)
        assertEquals(5, r.capacity)
        assertEquals(10, r.slotThickness)
        assertTrue(r.fits)
        assertEquals(0, r.overflow)
        assertTrue(r.removable.isEmpty())
        assertEquals(SlotStage.Ready, h.stage())
    }

    @Test
    fun `exact capacity fit reports ready`() {
        val h = host()
        val r = h.plan(5, 30, 6, 100L)
        assertEquals(5, r.capacity)
        assertTrue(r.fits)
        assertEquals(SlotStage.Ready, h.stage())
    }

    @Test
    fun `overflow sheets degrade and suggest tail indexes`() {
        val h = host()
        val r = h.plan(7, 30, 6, 100L)
        assertEquals(5, r.capacity)
        assertEquals(4, r.slotThickness)
        assertFalse(r.fits)
        assertEquals(2, r.overflow)
        assertEquals(listOf(5, 6), r.removable)
        assertEquals(SlotStage.Degraded, h.stage())
    }

    @Test
    fun `zero capacity suggests every index`() {
        val h = host()
        val r = h.plan(2, 3, 6, 100L)
        assertEquals(0, r.capacity)
        assertEquals(1, r.slotThickness)
        assertEquals(2, r.overflow)
        assertEquals(listOf(0, 1), r.removable)
        assertEquals(SlotStage.Degraded, h.stage())
    }

    @Test
    fun `zero sheet thickness yields failed stage`() {
        val h = host()
        val r = h.plan(2, 30, 0, 100L)
        assertEquals(SlotStage.Failed, h.stage())
        assertEquals(0, r.capacity)
    }

    @Test
    fun `negative sheet thickness yields failed stage`() {
        val h = host()
        val r = h.plan(2, 30, -4, 100L)
        assertEquals(SlotStage.Failed, h.stage())
    }

    @Test
    fun `negative spine thickness yields failed stage`() {
        val h = host()
        val r = h.plan(2, -30, 6, 100L)
        assertEquals(SlotStage.Failed, h.stage())
    }

    @Test
    fun `negative sheet count yields failed stage`() {
        val h = host()
        val r = h.plan(-1, 30, 6, 100L)
        assertEquals(SlotStage.Failed, h.stage())
    }

    @Test
    fun `zero sheet count yields empty stage`() {
        val h = host()
        val r = h.plan(0, 30, 6, 100L)
        assertEquals(SlotStage.Empty, h.stage())
        assertEquals(0, r.capacity)
        assertEquals(0, r.slotThickness)
    }

    @Test
    fun `slot thickness uses integer truncation`() {
        val h = host()
        val r = h.plan(7, 30, 6, 100L)
        assertEquals(4, r.slotThickness)
    }

    @Test
    fun `one overflow sheet suggests last index`() {
        val h = host()
        val r = h.plan(6, 30, 6, 100L)
        assertEquals(5, r.capacity)
        assertEquals(1, r.overflow)
        assertEquals(listOf(5), r.removable)
        assertEquals(SlotStage.Degraded, h.stage())
    }

    @Test
    fun `divisible spine gives even slot thickness`() {
        val h = host()
        val r = h.plan(4, 24, 4, 100L)
        assertEquals(6, r.capacity)
        assertEquals(6, r.slotThickness)
        assertTrue(r.fits)
    }

    @Test
    fun `stats record ready degraded empty failed and removal`() {
        val h = host()
        h.plan(3, 30, 6, 1L)
        h.plan(7, 30, 6, 2L)
        h.plan(0, 30, 6, 3L)
        h.plan(-1, 30, 6, 4L)
        val snap = h.stats().snapshot()
        assertEquals(4L, snap["events"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["empty"])
        assertEquals(1L, snap["failed"])
        assertEquals(1L, snap["overCapacity"])
        assertEquals(2L, snap["suggestedRemoval"])
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.plan(3, 30, 6, 100L)
        h.accept(SlotEvent.Reset)
        assertEquals(SlotStage.Empty, h.stage())
        assertEquals(0, h.state().requested)
        assertTrue(h.state().removable.isEmpty())
    }

    @Test
    fun `accept plan event routes to plan`() {
        val h = host()
        val event = SlotEvent.Plan(3, 30, 6, 7L)
        val r = h.accept(event)
        assertEquals(SlotStage.Ready, h.stage())
        assertTrue(r.fits)
        assertEquals(7L, r.nowMs)
    }

    @Test
    fun `capacity never goes negative on thin spine`() {
        val h = host()
        val r = h.plan(4, 2, 6, 100L)
        assertEquals(0, r.capacity)
        assertEquals(4, r.overflow)
        assertEquals(listOf(0, 1, 2, 3), r.removable)
    }
}
