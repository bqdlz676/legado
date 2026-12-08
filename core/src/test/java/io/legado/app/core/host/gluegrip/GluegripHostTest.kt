package io.legado.app.core.host.gluegrip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拉力承力单测：逐条对照派单判据，断言每页承力、脱页判定、建议拉力、
 * 文案键、命中原因与统计具体值。
 */
class GluegripHostTest {

    private fun host() = GluegripHost()

    @Test
    fun `firm grip reports ready with ready key`() {
        val h = host()
        val r = h.probe(900, 5)
        assertEquals(GripStage.Ready, h.stage())
        assertEquals("glue.grip.ready", r.key)
        assertEquals("ok", r.reason)
        assertEquals(180L, r.forcePerPage)
        assertFalse(r.detached)
        assertEquals(900, r.suggestedPull)
    }

    @Test
    fun `loose grip reports degraded and loose key`() {
        val h = host()
        val r = h.probe(300, 5)
        assertEquals(GripStage.Degraded, h.stage())
        assertEquals("glue.grip.loose", r.key)
        assertEquals("loose", r.reason)
        assertEquals(60L, r.forcePerPage)
        assertTrue(r.detached)
        assertEquals(750, r.suggestedPull)
    }

    @Test
    fun `per page exactly one hundred fifty holds firm`() {
        val h = host()
        val r = h.probe(750, 5)
        assertEquals(150L, r.forcePerPage)
        assertFalse(r.detached)
        assertEquals(GripStage.Ready, h.stage())
    }

    @Test
    fun `per page one hundred forty nine detaches`() {
        val h = host()
        val r = h.probe(749, 5)
        assertEquals(149L, r.forcePerPage)
        assertTrue(r.detached)
        assertEquals(GripStage.Degraded, h.stage())
    }

    @Test
    fun `zero force leaves every page loose`() {
        val h = host()
        val r = h.probe(0, 4)
        assertEquals(0L, r.forcePerPage)
        assertTrue(r.detached)
        assertEquals(600, r.suggestedPull)
    }

    @Test
    fun `upper bound force one thousand is valid`() {
        val h = host()
        val r = h.probe(1000, 5)
        assertEquals(200L, r.forcePerPage)
        assertFalse(r.detached)
        assertEquals(GripStage.Ready, h.stage())
    }

    @Test
    fun `force above one thousand reports failed`() {
        val h = host()
        val r = h.probe(1001, 5)
        assertEquals(GripStage.Failed, h.stage())
        assertEquals("glue.grip.force", r.key)
        assertEquals("force", r.reason)
    }

    @Test
    fun `negative force reports failed`() {
        val h = host()
        val r = h.probe(-1, 5)
        assertEquals(GripStage.Failed, h.stage())
        assertEquals("force", r.reason)
    }

    @Test
    fun `zero pages reports empty stage`() {
        val h = host()
        val r = h.probe(500, 0)
        assertEquals(GripStage.Empty, h.stage())
        assertEquals("glue.grip.pages", r.key)
        assertEquals("pages", r.reason)
        assertEquals(0L, r.forcePerPage)
    }

    @Test
    fun `negative pages reports failed`() {
        val h = host()
        val r = h.probe(500, -3)
        assertEquals(GripStage.Failed, h.stage())
        assertEquals("glue.grip.pagesneg", r.key)
        assertEquals("pagesneg", r.reason)
    }

    @Test
    fun `suggested pull caps at one thousand`() {
        val h = host()
        val r = h.probe(100, 20)
        assertEquals(5L, r.forcePerPage)
        assertTrue(r.detached)
        assertEquals(1000, r.suggestedPull)
    }

    @Test
    fun `division lands exactly on threshold`() {
        val h = host()
        val r = h.probe(600, 4)
        assertEquals(150L, r.forcePerPage)
        assertFalse(r.detached)
    }

    @Test
    fun `stats accumulate ready degraded empty failed separately`() {
        val h = host()
        h.probe(900, 5)
        h.probe(300, 5)
        h.probe(500, 0)
        h.probe(1001, 5)
        val s = h.stats()
        assertEquals(4L, s.events)
        assertEquals(1L, s.ready)
        assertEquals(1L, s.degraded)
        assertEquals(1L, s.empty)
        assertEquals(1L, s.failed)
        assertEquals(1L, s.holdsFirm)
        assertEquals(1L, s.detachedRisk)
        assertEquals(1L, s.pagesZero)
        assertEquals(1L, s.forceOutOfRange)
    }

    @Test
    fun `probe through accept probe event path`() {
        val h = host()
        val r = h.accept(GripEvent.Probe(800, 4))
        assertEquals(GripStage.Ready, h.stage())
        assertEquals(200L, r.forcePerPage)
        assertEquals(800, r.pullForce)
        assertEquals(4, r.pageCount)
    }

    @Test
    fun `reset returns to idle empty stage`() {
        val h = host()
        h.probe(900, 5)
        val r = h.accept(GripEvent.Reset)
        assertEquals(GripStage.Empty, h.stage())
        assertEquals("", r.key)
        assertEquals("ok", r.reason)
    }

    @Test
    fun `snapshot map exposes fixed count keys`() {
        val h = host()
        h.probe(900, 5)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["ready"])
        assertEquals(0L, snap["failed"])
        assertEquals(1L, snap["events"])
    }

    @Test
    fun `拉力越界优先于页数负判定`() {
        val h = host()
        assertEquals("force", h.probe(1001, -3).reason)
    }

    @Test
    fun `页数负细分计数复位后保留`() {
        val h = host()
        h.probe(500, -3)
        h.accept(GripEvent.Reset)
        val s = h.stats()
        assertEquals(1L, s.events)
        assertEquals(1L, s.failed)
        assertEquals(1L, s.pagesNegative)
        assertEquals(GripStage.Empty, h.stage())
    }
}
