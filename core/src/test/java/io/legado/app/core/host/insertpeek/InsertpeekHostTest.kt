package io.legado.app.core.host.insertpeek

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 露出角热区单测：逐条对照派单判据，断言可点区域宽高、命中结果与放大标记具体值。
 */
class InsertpeekHostTest {

    private fun host() = InsertpeekHost()

    @Test
    fun `tap inside region reports hit and no enlarge`() {
        val h = host()
        val r = h.probe(40, 30, 10, 5, 24, 24, 100L)
        assertEquals(40, r.regionW)
        assertEquals(30, r.regionH)
        assertTrue(r.hit)
        assertFalse(r.needEnlarge)
        assertEquals(PeekStage.Ready, h.stage())
    }

    @Test
    fun `right edge is excluded from hit region`() {
        val h = host()
        val r = h.probe(40, 30, 40, 5, 24, 24, 100L)
        assertFalse(r.hit)
        assertEquals(PeekStage.Ready, h.stage())
    }

    @Test
    fun `bottom edge is excluded from hit region`() {
        val h = host()
        val r = h.probe(40, 30, 10, 30, 24, 24, 100L)
        assertFalse(r.hit)
        assertEquals(PeekStage.Ready, h.stage())
    }

    @Test
    fun `tap far outside reports miss`() {
        val h = host()
        val r = h.probe(40, 30, 55, 20, 24, 24, 100L)
        assertFalse(r.hit)
        assertEquals(PeekStage.Ready, h.stage())
    }

    @Test
    fun `negative y clamps to origin and degrades`() {
        val h = host()
        val r = h.probe(40, 30, 10, -2, 24, 24, 100L)
        // 负坐标夹紧到原点，原点仍落在区域内即命中（InsertpeekHost.kt L64-72）；降级由 rawNegative 另判。
        assertTrue(r.hit)
        assertEquals(PeekStage.Degraded, h.stage())
    }

    @Test
    fun `negative x clamps to origin and degrades`() {
        val h = host()
        val r = h.probe(40, 30, -4, 5, 24, 24, 100L)
        // 负坐标夹紧到原点，原点仍落在区域内即命中（InsertpeekHost.kt L64-72）；降级由 rawNegative 另判。
        assertTrue(r.hit)
        assertEquals(PeekStage.Degraded, h.stage())
    }

    @Test
    fun `narrow width flags enlarge`() {
        val h = host()
        val r = h.probe(12, 30, 0, 0, 24, 24, 100L)
        assertTrue(r.needEnlarge)
        assertEquals(PeekStage.Ready, h.stage())
    }

    @Test
    fun `short height flags enlarge`() {
        val h = host()
        val r = h.probe(40, 10, 0, 0, 24, 24, 100L)
        assertTrue(r.needEnlarge)
    }

    @Test
    fun `zero protrude yields empty stage`() {
        val h = host()
        val r = h.probe(0, 30, 0, 0, 24, 24, 100L)
        assertEquals(PeekStage.Empty, h.stage())
        assertEquals(0, r.regionW)
        assertFalse(r.hit)
    }

    @Test
    fun `negative protrude yields failed stage`() {
        val h = host()
        val r = h.probe(-3, 30, 0, 0, 24, 24, 100L)
        assertEquals(PeekStage.Failed, h.stage())
    }

    @Test
    fun `negative corner height yields failed stage`() {
        val h = host()
        val r = h.probe(40, -1, 0, 0, 24, 24, 100L)
        assertEquals(PeekStage.Failed, h.stage())
    }

    @Test
    fun `zero minimum width yields failed stage`() {
        val h = host()
        val r = h.probe(40, 30, 0, 0, 0, 24, 100L)
        assertEquals(PeekStage.Failed, h.stage())
    }

    @Test
    fun `negative minimum height yields failed stage`() {
        val h = host()
        val r = h.probe(40, 30, 0, 0, 24, -5, 100L)
        assertEquals(PeekStage.Failed, h.stage())
    }

    @Test
    fun `origin corner counts as hit`() {
        val h = host()
        val r = h.probe(40, 30, 0, 0, 24, 24, 100L)
        assertTrue(r.hit)
    }

    @Test
    fun `stats record hit enlarge ready degraded empty failed`() {
        val h = host()
        h.probe(40, 30, 10, 5, 24, 24, 1L)
        h.probe(12, 30, 0, 0, 24, 24, 2L)
        h.probe(40, 30, -1, 5, 24, 24, 3L)
        h.probe(0, 30, 0, 0, 24, 24, 4L)
        h.probe(-1, 30, 0, 0, 24, 24, 5L)
        val snap = h.stats().snapshot()
        assertEquals(5L, snap["events"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["empty"])
        assertEquals(1L, snap["failed"])
        assertEquals(1L, snap["hit"])
        assertEquals(1L, snap["enlarge"])
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.probe(40, 30, 10, 5, 24, 24, 100L)
        h.accept(PeekEvent.Reset)
        assertEquals(PeekStage.Empty, h.stage())
        assertEquals(0, h.state().regionW)
        assertFalse(h.state().hit)
    }

    @Test
    fun `accept probe event routes to probe`() {
        val h = host()
        val event = PeekEvent.Probe(40, 30, 10, 5, 24, 24, 7L)
        val r = h.accept(event)
        assertEquals(PeekStage.Ready, h.stage())
        assertTrue(r.hit)
        assertEquals(7L, r.nowMs)
    }

    @Test
    fun `corner height zero cannot be hit`() {
        val h = host()
        val r = h.probe(40, 0, 0, 0, 24, 24, 100L)
        assertFalse(r.hit)
        assertTrue(r.needEnlarge)
    }
}
