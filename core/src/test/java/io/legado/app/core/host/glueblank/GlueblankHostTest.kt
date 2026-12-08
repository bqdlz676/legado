package io.legado.app.core.host.glueblank

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 胶装空态单测：逐条对照派单判据，断言文案键、命中原因、建议、状态与
 * 统计具体值。
 */
class GlueblankHostTest {

    private fun host() = GlueblankHost()

    @Test
    fun `zero spine height reports empty height key`() {
        val h = host()
        val r = h.probe(0, 5, 10)
        assertEquals(GlueBlankStage.Empty, h.stage())
        assertEquals("glue.blank.height", r.key)
        assertEquals("height", r.reason)
    }

    @Test
    fun `negative glue thickness reports failed thickness key`() {
        val h = host()
        val r = h.probe(200, -1, 10)
        assertEquals(GlueBlankStage.Failed, h.stage())
        assertEquals("glue.blank.thickness", r.key)
        assertEquals("thickness", r.reason)
    }

    @Test
    fun `zero pages reports empty pages key`() {
        val h = host()
        val r = h.probe(200, 5, 0)
        assertEquals(GlueBlankStage.Empty, h.stage())
        assertEquals("glue.blank.pages", r.key)
        assertEquals("pages", r.reason)
    }

    @Test
    fun `zero glue thickness reports degraded borderline key`() {
        val h = host()
        val r = h.probe(200, 0, 10)
        assertEquals(GlueBlankStage.Degraded, h.stage())
        assertEquals("glue.blank.thicknesszero", r.key)
        assertEquals("thicknesszero", r.reason)
    }

    @Test
    fun `minimum valid parameters report ready`() {
        val h = host()
        val r = h.probe(1, 1, 1)
        assertEquals(GlueBlankStage.Ready, h.stage())
        assertEquals("glue.blank.ready", r.key)
        assertEquals("ok", r.reason)
    }

    @Test
    fun `negative spine height reports failed heightneg`() {
        val h = host()
        val r = h.probe(-2, 5, 10)
        assertEquals(GlueBlankStage.Failed, h.stage())
        assertEquals("glue.blank.heightneg", r.key)
        assertEquals("heightneg", r.reason)
    }

    @Test
    fun `negative pages reports failed pagesneg`() {
        val h = host()
        val r = h.probe(200, 5, -3)
        assertEquals(GlueBlankStage.Failed, h.stage())
        assertEquals("glue.blank.pagesneg", r.key)
        assertEquals("pagesneg", r.reason)
    }

    @Test
    fun `height empty carries measurement suggestion`() {
        val h = host()
        val r = h.probe(0, 5, 10)
        assertEquals("量取书脊高度后再执行胶装。", r.suggestion)
        assertEquals("书脊高为 0，尚未测量书脊。", r.message)
    }

    @Test
    fun `thickness illegal carries parameter suggestion`() {
        val h = host()
        val r = h.probe(200, -1, 10)
        assertEquals("核对上胶厚，确保为非负整数毫米。", r.suggestion)
    }

    @Test
    fun `stats accumulate ready degraded empty failed separately`() {
        val h = host()
        h.probe(200, 5, 30)
        h.probe(200, 0, 10)
        h.probe(0, 5, 10)
        h.probe(200, 5, 0)
        h.probe(-1, 5, 10)
        val s = h.stats()
        assertEquals(5L, s.events)
        assertEquals(1L, s.ready)
        assertEquals(1L, s.degraded)
        assertEquals(2L, s.empty)
        assertEquals(1L, s.failed)
        assertEquals(1L, s.heightZero)
        // 本批无 glueThickness<0 用例（#2 胶厚为 0 走 degraded），thicknessIllegal=0
        assertEquals(0L, s.thicknessIllegal)
        assertEquals(1L, s.pagesZero)
        assertEquals(1L, s.borderlineZero)
        assertEquals(1L, s.heightNegative)
    }

    @Test
    fun `probe through accept probe event path`() {
        val h = host()
        val r = h.accept(GlueBlankEvent.Probe(180, 6, 24))
        assertEquals(GlueBlankStage.Ready, h.stage())
        assertEquals(180, r.spineHeight)
        assertEquals(6, r.glueThickness)
        assertEquals(24, r.pageCount)
    }

    @Test
    fun `reset returns to idle empty stage`() {
        val h = host()
        h.probe(200, 5, 30)
        val r = h.accept(GlueBlankEvent.Reset)
        assertEquals(GlueBlankStage.Empty, h.stage())
        assertEquals("", r.key)
        assertEquals("ok", r.reason)
    }

    @Test
    fun `negative thickness outranks zero height in precedence`() {
        val h = host()
        val r = h.probe(0, -1, 10)
        assertEquals(GlueBlankStage.Failed, h.stage())
        assertEquals("thickness", r.reason)
    }

    @Test
    fun `ready normal parameters carry ready message`() {
        val h = host()
        val r = h.probe(200, 5, 30)
        assertEquals("装订参数齐全，可以上胶压合。", r.message)
        assertEquals("确认对齐书芯后压合定型。", r.suggestion)
    }

    @Test
    fun `state returns last probed result`() {
        val h = host()
        h.probe(200, 5, 0)
        assertEquals("glue.blank.pages", h.state().key)
        assertEquals(0, h.state().pageCount)
    }

    @Test
    fun `snapshot map exposes fixed count keys`() {
        val h = host()
        h.probe(200, 5, 30)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["ready"])
        assertEquals(0L, snap["failed"])
        assertEquals(1L, snap["events"])
    }

    @Test
    fun `多负值优先级书脊负先于页数负`() {
        val h = host()
        assertEquals("heightneg", h.probe(-1, 5, -3).reason)
        val h2 = host()
        assertEquals("pagesneg", h2.probe(0, 5, -3).reason)
    }

    @Test
    fun `页数负细分计数复位后保留`() {
        val h = host()
        h.probe(200, 5, -3)
        h.accept(GlueBlankEvent.Reset)
        val s = h.stats()
        assertEquals(1L, s.events)
        assertEquals(1L, s.failed)
        assertEquals(1L, s.pagesNegative)
        assertEquals(GlueBlankStage.Empty, h.stage())
    }
}
