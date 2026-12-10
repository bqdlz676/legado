package io.legado.app.core.host.gluebed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 上胶量单测：逐条对照派单判据，断言胶量、够浸判定、建议厚度、文案键、
 * 命中原因与统计具体值。
 */
class GluebedHostTest {

    private fun host() = GluebedHost()

    @Test
    fun `soaked thickness reports ready with ready key`() {
        val h = host()
        val r = h.probe(200, 10, 20)
        assertEquals(BedStage.Ready, h.stage())
        assertEquals("glue.bed.ready", r.key)
        assertEquals("ok", r.reason)
        assertTrue(r.enoughSoaked)
        assertEquals(200L, r.glueAmountCubicCm)
        assertEquals(10, r.suggestedThickness)
    }

    @Test
    fun `thin thickness reports degraded and thin key`() {
        val h = host()
        val r = h.probe(200, 5, 20)
        assertEquals(BedStage.Degraded, h.stage())
        assertEquals("glue.bed.thin", r.key)
        assertEquals("thin", r.reason)
        assertFalse(r.enoughSoaked)
        assertEquals(10, r.suggestedThickness)
    }

    @Test
    fun `zero pages reports empty stage`() {
        val h = host()
        val r = h.probe(200, 5, 0)
        assertEquals(BedStage.Empty, h.stage())
        assertEquals("glue.bed.pages", r.key)
        assertEquals("pages", r.reason)
        assertEquals(0L, r.glueAmountCubicCm)
    }

    @Test
    fun `negative pages reports empty stage as well`() {
        val h = host()
        val r = h.probe(200, 5, -4)
        assertEquals(BedStage.Empty, h.stage())
        assertEquals("glue.bed.pages", r.key)
    }

    @Test
    fun `negative spine height reports failed stage`() {
        val h = host()
        val r = h.probe(-1, 5, 20)
        assertEquals(BedStage.Failed, h.stage())
        assertEquals("glue.bed.illegal", r.key)
        assertEquals("illegal", r.reason)
    }

    @Test
    fun `negative glue thickness reports failed stage`() {
        val h = host()
        val r = h.probe(200, -2, 20)
        assertEquals(BedStage.Failed, h.stage())
        assertEquals("glue.bed.illegal", r.key)
    }

    @Test
    fun `glue amount is integer cubic centimeter approximation`() {
        val h = host()
        val r = h.probe(100, 4, 10)
        assertEquals(40L, r.glueAmountCubicCm)
    }

    @Test
    fun `thickness equal to half pages is enough`() {
        val h = host()
        val r = h.probe(180, 10, 20)
        assertTrue(r.enoughSoaked)
        assertEquals(BedStage.Ready, h.stage())
    }

    @Test
    fun `thickness one below half pages is not enough`() {
        val h = host()
        val r = h.probe(180, 9, 20)
        assertFalse(r.enoughSoaked)
        assertEquals(BedStage.Degraded, h.stage())
    }

    @Test
    fun `suggested thickness rises to minimum when thin`() {
        val h = host()
        val r = h.probe(180, 3, 20)
        assertEquals(10, r.suggestedThickness)
    }

    @Test
    fun `suggested thickness keeps current when above minimum`() {
        val h = host()
        val r = h.probe(180, 8, 10)
        assertEquals(8, r.suggestedThickness)
        assertTrue(r.enoughSoaked)
    }

    @Test
    fun `odd pages round half up for soaking`() {
        val h = host()
        val r = h.probe(180, 2, 5)
        assertFalse(r.enoughSoaked)
        assertEquals(3, r.suggestedThickness)
        assertEquals(BedStage.Degraded, h.stage())
    }

    @Test
    fun `large dimensions multiply through long without overflow`() {
        val h = host()
        val r = h.probe(50000, 100, 100)
        assertEquals(500000L, r.glueAmountCubicCm)
        assertTrue(r.enoughSoaked)
    }

    @Test
    fun `stats accumulate ready degraded empty failed separately`() {
        val h = host()
        h.probe(200, 10, 20)
        h.probe(200, 5, 20)
        h.probe(200, 5, 0)
        h.probe(-1, 5, 20)
        val s = h.stats()
        assertEquals(4L, s.events)
        assertEquals(1L, s.ready)
        assertEquals(1L, s.degraded)
        assertEquals(1L, s.empty)
        assertEquals(1L, s.failed)
        assertEquals(1L, s.soakedOk)
        assertEquals(1L, s.soakedThin)
        assertEquals(1L, s.pagesZero)
        assertEquals(1L, s.illegalNegative)
    }

    @Test
    fun `reset returns to idle empty stage`() {
        val h = host()
        h.probe(200, 10, 20)
        val r = h.accept(BedEvent.Reset)
        assertEquals(BedStage.Empty, h.stage())
        assertEquals("", r.key)
        assertEquals("ok", r.reason)
    }

    @Test
    fun `probe through accept probe event path`() {
        val h = host()
        val r = h.accept(BedEvent.Probe(160, 8, 16))
        assertEquals(BedStage.Ready, h.stage())
        assertEquals("glue.bed.ready", r.key)
        assertEquals(160, r.spineHeight)
        assertEquals(8, r.glueThickness)
        assertEquals(16, r.pageCount)
    }

    @Test
    fun `initial idle state is empty before any probe`() {
        val h = host()
        assertEquals(BedStage.Empty, h.stage())
        assertEquals(0L, h.state().glueAmountCubicCm)
    }

    @Test
    fun `snapshot map exposes fixed count keys`() {
        val h = host()
        h.probe(200, 10, 20)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["ready"])
        assertEquals(0L, snap["failed"])
        assertEquals(1L, snap["events"])
    }

    @Test
    fun `复位回到空闲但累计计数保留不清零`() {
        val h = host()
        h.probe(200, 10, 20)
        h.accept(BedEvent.Reset)
        val s = h.stats()
        assertEquals(1L, s.events)
        assertEquals(1L, s.ready)
        assertEquals(BedStage.Empty, h.stage())
    }

    @Test
    fun `书脊负且页数零优先判非法而非空页`() {
        val h = host()
        val r = h.probe(-1, 5, 0)
        assertEquals(BedStage.Failed, h.stage())
        assertEquals(0L, h.stats().empty)
        assertEquals(1L, h.stats().failed)
        assertEquals(1L, h.stats().illegalNegative)
    }
}
