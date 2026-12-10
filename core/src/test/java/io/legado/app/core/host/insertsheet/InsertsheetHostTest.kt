package io.legado.app.core.host.insertsheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 夹页定位单测：逐条对照派单判据，断言槽位、纵向位置、越封皮宽度与状态具体值。
 */
class InsertsheetHostTest {

    private fun host() = InsertsheetHost()

    @Test
    fun `middle sheet keeps slot and vertical position`() {
        val h = host()
        val r = h.place(1, 4, 80, 400, 12, 8, 100L)
        assertEquals(1, r.index)
        assertEquals(20, r.slotThickness)
        assertEquals(20, r.edgeX)
        assertEquals(100, r.verticalY)
        assertEquals(4, r.protrudeWidth)
        assertTrue(r.beyondCover)
        assertFalse(r.clamped)
        assertEquals(SheetStage.Ready, h.stage())
    }

    @Test
    fun `top sheet sits at zero origin`() {
        val h = host()
        val r = h.place(0, 4, 80, 400, 12, 8, 100L)
        assertEquals(0, r.edgeX)
        assertEquals(0, r.verticalY)
        assertEquals(20, r.slotThickness)
        assertEquals(SheetStage.Ready, h.stage())
    }

    @Test
    fun `last sheet reaches final slot`() {
        val h = host()
        val r = h.place(3, 4, 80, 400, 12, 8, 100L)
        assertEquals(3, r.index)
        assertEquals(60, r.edgeX)
        assertEquals(300, r.verticalY)
        assertEquals(20, r.slotThickness)
    }

    @Test
    fun `sheet flush with cover does not protrude past cover`() {
        val h = host()
        val r = h.place(1, 4, 80, 400, 8, 8, 100L)
        assertEquals(0, r.protrudeWidth)
        assertFalse(r.beyondCover)
    }

    @Test
    fun `sheet recessed behind cover does not protrude past cover`() {
        val h = host()
        val r = h.place(1, 4, 80, 400, 5, 8, 100L)
        assertEquals(0, r.protrudeWidth)
        assertFalse(r.beyondCover)
    }

    @Test
    fun `negative index clamps to zero and degrades`() {
        val h = host()
        val r = h.place(-3, 4, 80, 400, 12, 8, 100L)
        assertEquals(0, r.index)
        assertEquals(0, r.edgeX)
        assertTrue(r.clamped)
        assertEquals(SheetStage.Degraded, h.stage())
    }

    @Test
    fun `index beyond count clamps to last slot`() {
        val h = host()
        val r = h.place(9, 4, 80, 400, 12, 8, 100L)
        assertEquals(3, r.index)
        assertEquals(60, r.edgeX)
        assertTrue(r.clamped)
        assertEquals(SheetStage.Degraded, h.stage())
    }

    @Test
    fun `zero total sheets yields empty stage`() {
        val h = host()
        val r = h.place(0, 0, 80, 400, 12, 8, 100L)
        assertEquals(SheetStage.Empty, h.stage())
        assertEquals(0, r.slotThickness)
        assertEquals(0, r.verticalY)
    }

    @Test
    fun `negative book thickness yields failed stage`() {
        val h = host()
        val r = h.place(0, 4, -1, 400, 12, 8, 100L)
        assertEquals(SheetStage.Failed, h.stage())
        assertEquals(0, r.protrudeWidth)
    }

    @Test
    fun `negative book height yields failed stage`() {
        val h = host()
        val r = h.place(0, 4, 80, -9, 12, 8, 100L)
        assertEquals(SheetStage.Failed, h.stage())
    }

    @Test
    fun `negative sheet protrude yields failed stage`() {
        val h = host()
        val r = h.place(0, 4, 80, 400, -2, 8, 100L)
        assertEquals(SheetStage.Failed, h.stage())
    }

    @Test
    fun `negative cover overhang yields failed stage`() {
        val h = host()
        val r = h.place(0, 4, 80, 400, 12, -1, 100L)
        assertEquals(SheetStage.Failed, h.stage())
    }

    @Test
    fun `zero thickness still ready with zero slot`() {
        val h = host()
        val r = h.place(1, 4, 0, 400, 12, 8, 100L)
        assertEquals(0, r.slotThickness)
        assertEquals(0, r.edgeX)
        assertEquals(100, r.verticalY)
        assertEquals(SheetStage.Ready, h.stage())
    }

    @Test
    fun `large protrude reports full overhang beyond cover`() {
        val h = host()
        val r = h.place(2, 4, 80, 400, 30, 8, 100L)
        assertEquals(22, r.protrudeWidth)
        assertTrue(r.beyondCover)
    }

    @Test
    fun `single sheet sits at zero vertical and full thickness`() {
        val h = host()
        val r = h.place(0, 1, 50, 300, 10, 6, 100L)
        assertEquals(50, r.slotThickness)
        assertEquals(0, r.edgeX)
        assertEquals(0, r.verticalY)
        assertEquals(SheetStage.Ready, h.stage())
    }

    @Test
    fun `stats record ready degraded empty and failed`() {
        val h = host()
        h.place(1, 4, 80, 400, 12, 8, 1L)
        h.place(-2, 4, 80, 400, 12, 8, 2L)
        h.place(0, 0, 80, 400, 12, 8, 3L)
        h.place(0, 4, -1, 400, 12, 8, 4L)
        val snap = h.stats().snapshot()
        assertEquals(4L, snap["events"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["empty"])
        assertEquals(1L, snap["failed"])
        assertEquals(1L, snap["clamped"])
    }

    @Test
    fun `stats count beyond cover`() {
        val h = host()
        h.place(0, 4, 80, 400, 12, 8, 1L)
        h.place(1, 4, 80, 400, 5, 8, 2L)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["beyondCover"])
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.place(1, 4, 80, 400, 12, 8, 100L)
        h.accept(SheetEvent.Reset)
        assertEquals(SheetStage.Empty, h.stage())
        assertEquals(0, h.state().index)
        assertEquals(0, h.state().verticalY)
    }

    @Test
    fun `accept place event routes to place`() {
        val h = host()
        val event = SheetEvent.Place(2, 4, 80, 400, 12, 8, 7L)
        val r = h.accept(event)
        assertEquals(SheetStage.Ready, h.stage())
        assertEquals(40, r.edgeX)
        assertEquals(7L, r.nowMs)
    }
}
