package io.legado.app.core.host.medgeseal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 封边耗材单测：逐条对照派单判据，断言每页耗材、总长、够用标志、缺口与统计具体值。
 */
class MedgesealHostTest {

    private fun host() = MedgesealHost()

    @Test
    fun `ready seal keeps total within limit`() {
        val h = host()
        val r = h.probe(10, 20, 500, 100L)
        assertEquals(MedgesealStage.Ready, h.stage())
        assertEquals(20, r.perPageLength)
        assertEquals(400, r.totalLength)
        assertTrue(r.enough)
        assertEquals(0, r.deficit)
        assertEquals("ok", r.reason)
        assertEquals(100L, r.nowMs)
    }

    @Test
    fun `short seal degrades and reports deficit`() {
        val h = host()
        val r = h.probe(10, 20, 300, 10L)
        assertEquals(MedgesealStage.Degraded, h.stage())
        assertEquals(400, r.totalLength)
        assertFalse(r.enough)
        assertEquals(100, r.deficit)
        assertEquals("short", r.reason)
    }

    @Test
    fun `per page length is twice seal width`() {
        val h = host()
        val r = h.probe(7, 1, 100, 5L)
        assertEquals(14, r.perPageLength)
        assertEquals(14, r.totalLength)
    }

    @Test
    fun `total length multiplies per page by page count`() {
        val h = host()
        val r = h.probe(5, 12, 200, 7L)
        assertEquals(10, r.perPageLength)
        assertEquals(120, r.totalLength)
        assertTrue(r.enough)
    }

    @Test
    fun `equal total and limit stays enough`() {
        val h = host()
        val r = h.probe(10, 20, 400, 9L)
        assertEquals(MedgesealStage.Ready, h.stage())
        assertTrue(r.enough)
        assertEquals(0, r.deficit)
    }

    @Test
    fun `one over limit reports short`() {
        val h = host()
        val r = h.probe(10, 20, 399, 9L)
        assertEquals(MedgesealStage.Degraded, h.stage())
        assertFalse(r.enough)
        assertEquals(1, r.deficit)
        assertEquals("short", r.reason)
    }

    @Test
    fun `zero seal width reports empty zero`() {
        val h = host()
        val r = h.probe(0, 20, 500, 10L)
        assertEquals(MedgesealStage.Empty, h.stage())
        assertEquals("zero", r.reason)
        assertEquals(0, r.totalLength)
    }

    @Test
    fun `zero page count reports empty zero`() {
        val h = host()
        val r = h.probe(10, 0, 500, 10L)
        assertEquals(MedgesealStage.Empty, h.stage())
        assertEquals("zero", r.reason)
    }

    @Test
    fun `zero total limit reports empty zero`() {
        val h = host()
        val r = h.probe(10, 20, 0, 10L)
        assertEquals(MedgesealStage.Empty, h.stage())
        assertEquals("zero", r.reason)
    }

    @Test
    fun `negative seal width reports failed`() {
        val h = host()
        val r = h.probe(-1, 20, 500, 10L)
        assertEquals(MedgesealStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `negative page count reports failed`() {
        val h = host()
        val r = h.probe(10, -4, 500, 10L)
        assertEquals(MedgesealStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `negative total limit reports failed`() {
        val h = host()
        val r = h.probe(10, 20, -7, 10L)
        assertEquals(MedgesealStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `deficit stays zero while enough`() {
        val h = host()
        val r = h.probe(3, 8, 100, 3L)
        assertTrue(r.enough)
        assertEquals(0, r.deficit)
        assertEquals(48, r.totalLength)
    }

    @Test
    fun `stats count ready degraded empty failed`() {
        val h = host()
        h.probe(10, 20, 500, 1L)
        h.probe(10, 20, 300, 2L)
        h.probe(0, 20, 500, 3L)
        h.probe(-1, 20, 500, 4L)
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
        h.probe(10, 20, 500, 100L)
        h.accept(MedgesealEvent.Reset)
        assertEquals(MedgesealStage.Empty, h.stage())
        assertEquals(0, h.state().perPageLength)
        assertEquals(0, h.state().totalLength)
        assertFalse(h.state().enough)
    }

    @Test
    fun `accept probe event routes to probe`() {
        val h = host()
        val event = MedgesealEvent.Probe(6, 10, 200, 7L)
        val r = h.accept(event)
        assertEquals(MedgesealStage.Ready, h.stage())
        assertEquals(12, r.perPageLength)
        assertEquals(120, r.totalLength)
        assertEquals(7L, r.nowMs)
    }
}
