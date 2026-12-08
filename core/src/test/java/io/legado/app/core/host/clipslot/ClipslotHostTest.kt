package io.legado.app.core.host.clipslot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选区拆分单测：逐条对照派单判据，断言段内偏移、命中段数、总字数与夹紧状态具体值。
 */
class ClipslotHostTest {

    private fun host() = ClipslotHost()

    @Test
    fun `selection inside single segment keeps local offsets`() {
        val h = host()
        val r = h.split(2, 6, listOf(10), 100L)
        assertEquals(1, r.segmentCount)
        assertEquals(4, r.totalChars)
        assertEquals(2, r.clampedStart)
        assertEquals(6, r.clampedEnd)
        val piece = r.pieces[0]
        assertEquals(0, piece.segmentIndex)
        assertEquals(2, piece.segOffsetStart)
        assertEquals(6, piece.segOffsetEnd)
        assertEquals(4, piece.length)
        assertEquals(SlotStage.Ready, h.stage())
    }

    @Test
    fun `selection spanning two segments splits into two pieces`() {
        val h = host()
        val r = h.split(2, 7, listOf(4, 6), 100L)
        assertEquals(2, r.segmentCount)
        assertEquals(5, r.totalChars)
        val first = r.pieces[0]
        assertEquals(0, first.segmentIndex)
        assertEquals(2, first.segOffsetStart)
        assertEquals(4, first.segOffsetEnd)
        assertEquals(2, first.length)
        val second = r.pieces[1]
        assertEquals(1, second.segmentIndex)
        assertEquals(0, second.segOffsetStart)
        assertEquals(3, second.segOffsetEnd)
        assertEquals(3, second.length)
    }

    @Test
    fun `negative start clamps to zero and degrades`() {
        val h = host()
        val r = h.split(-3, 4, listOf(10), 100L)
        assertEquals(SlotStage.Degraded, h.stage())
        assertEquals(0, r.clampedStart)
        assertEquals(4, r.clampedEnd)
        assertEquals(4, r.totalChars)
        assertEquals(1, r.pieces.size)
    }

    @Test
    fun `negative end clamps to zero and yields empty`() {
        val h = host()
        val r = h.split(0, -3, listOf(10), 100L)
        assertEquals(SlotStage.Empty, h.stage())
        assertEquals(0, r.clampedStart)
        assertEquals(0, r.clampedEnd)
        assertEquals(0, r.totalChars)
        assertTrue(r.pieces.isEmpty())
    }

    @Test
    fun `end beyond total clamps to total`() {
        val h = host()
        val r = h.split(1, 99, listOf(10), 100L)
        assertEquals(SlotStage.Degraded, h.stage())
        assertEquals(1, r.clampedStart)
        assertEquals(10, r.clampedEnd)
        assertEquals(9, r.totalChars)
    }

    @Test
    fun `reversed selection swaps ends and degrades`() {
        val h = host()
        val r = h.split(8, 2, listOf(10), 100L)
        assertEquals(SlotStage.Degraded, h.stage())
        assertEquals(2, r.clampedStart)
        assertEquals(8, r.clampedEnd)
        assertEquals(6, r.totalChars)
    }

    @Test
    fun `negative segment length yields failed stage`() {
        val h = host()
        val r = h.split(0, 3, listOf(-1, 5), 100L)
        assertEquals(SlotStage.Failed, h.stage())
        assertEquals(0, r.segmentCount)
        assertTrue(r.pieces.isEmpty())
    }

    @Test
    fun `empty segment lengths yield empty stage`() {
        val h = host()
        val r = h.split(0, 4, emptyList(), 100L)
        assertEquals(SlotStage.Empty, h.stage())
        assertEquals(0, r.totalChars)
    }

    @Test
    fun `zero width selection yields empty stage`() {
        val h = host()
        val r = h.split(3, 3, listOf(10), 100L)
        assertEquals(SlotStage.Empty, h.stage())
        assertEquals(0, r.totalChars)
    }

    @Test
    fun `whole range covers every segment`() {
        val h = host()
        val r = h.split(0, 7, listOf(3, 4), 100L)
        assertEquals(2, r.segmentCount)
        assertEquals(7, r.totalChars)
        assertEquals(3, r.pieces[0].length)
        assertEquals(4, r.pieces[1].length)
    }

    @Test
    fun `stats record multi segment split`() {
        val h = host()
        h.split(2, 7, listOf(4, 6), 1L)
        val snap = h.stats().snapshot()
        // snapshot 计数为 Long（ClipslotStats:32），断言按 Long 字面量钉值
        assertEquals(1L, snap["multiSegment"])
        assertEquals(1L, snap["ready"])
    }

    @Test
    fun `stats record clamped out of bounds selection`() {
        val h = host()
        h.split(-2, 99, listOf(10), 1L)
        val snap = h.stats().snapshot()
        // snapshot 计数为 Long（ClipslotStats:32），断言按 Long 字面量钉值
        assertEquals(1L, snap["clamped"])
        assertEquals(1L, snap["degraded"])
    }

    @Test
    fun `middle range hits second and third segment`() {
        val h = host()
        val r = h.split(7, 12, listOf(5, 5, 5), 100L)
        assertEquals(2, r.segmentCount)
        assertEquals(5, r.totalChars)
        assertEquals(1, r.pieces[0].segmentIndex)
        assertEquals(2, r.pieces[0].segOffsetStart)
        assertEquals(5, r.pieces[0].segOffsetEnd)
        assertEquals(2, r.pieces[1].segmentIndex)
        assertEquals(0, r.pieces[1].segOffsetStart)
        assertEquals(2, r.pieces[1].segOffsetEnd)
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.split(0, 5, listOf(10), 100L)
        h.accept(SlotEvent.Reset)
        assertEquals(SlotStage.Empty, h.stage())
        assertEquals(0, h.state().segmentCount)
        assertEquals(0, h.state().totalChars)
    }

    @Test
    fun `single middle segment keeps local slice`() {
        val h = host()
        val r = h.split(5, 7, listOf(4, 4, 4), 100L)
        assertEquals(1, r.segmentCount)
        assertEquals(2, r.totalChars)
        assertEquals(1, r.pieces[0].segmentIndex)
        assertEquals(1, r.pieces[0].segOffsetStart)
        assertEquals(3, r.pieces[0].segOffsetEnd)
    }
}
