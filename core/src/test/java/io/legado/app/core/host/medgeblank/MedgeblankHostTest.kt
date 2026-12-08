package io.legado.app.core.host.medgeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态判定单测：逐条对照派单判据，断言空态类别、文案键、建议与统计具体值。
 */
class MedgeblankHostTest {

    private fun host() = MedgeblankHost()

    @Test
    fun `page width zero returns empty with copy key`() {
        val h = host()
        val r = h.classify(0, 6, 10, 100L)
        assertEquals(MedgeblankStage.Empty, h.stage())
        assertEquals(BlankKind.PageWidthZero, r.kind)
        assertEquals("medge.blank.page_width_zero", r.copyKey)
        assertEquals("请先填入页面宽度再核算切边尺寸", r.suggestion)
        assertEquals(1, r.zeroCount)
        assertEquals("zero", r.reason)
        assertEquals(100L, r.nowMs)
    }

    @Test
    fun `hole count zero returns empty with copy key`() {
        val h = host()
        val r = h.classify(800, 0, 10, 10L)
        assertEquals(MedgeblankStage.Empty, h.stage())
        assertEquals(BlankKind.HoleCountZero, r.kind)
        assertEquals("medge.blank.hole_count_zero", r.copyKey)
        assertEquals("请补充装订孔数量后再排列孔位", r.suggestion)
        assertEquals(1, r.zeroCount)
    }

    @Test
    fun `seal width zero returns empty with copy key`() {
        val h = host()
        val r = h.classify(800, 6, 0, 10L)
        assertEquals(MedgeblankStage.Empty, h.stage())
        assertEquals(BlankKind.SealWidthZero, r.kind)
        assertEquals("medge.blank.seal_width_zero", r.copyKey)
        assertEquals("请设置封边宽度以核算耗材总长", r.suggestion)
        assertEquals(1, r.zeroCount)
    }

    @Test
    fun `all positive returns ready none with empty copy`() {
        val h = host()
        val r = h.classify(800, 6, 10, 5L)
        assertEquals(MedgeblankStage.Ready, h.stage())
        assertEquals(BlankKind.None, r.kind)
        assertEquals("", r.copyKey)
        assertEquals("", r.suggestion)
        assertEquals(0, r.zeroCount)
        assertEquals("ok", r.reason)
    }

    @Test
    fun `two zeros degrade as compound with page primary`() {
        val h = host()
        val r = h.classify(0, 0, 10, 7L)
        assertEquals(MedgeblankStage.Degraded, h.stage())
        assertEquals(BlankKind.PageWidthZero, r.kind)
        assertEquals(2, r.zeroCount)
        assertEquals("compound", r.reason)
    }

    @Test
    fun `hole and seal zeros degrade with hole primary`() {
        val h = host()
        val r = h.classify(800, 0, 0, 9L)
        assertEquals(MedgeblankStage.Degraded, h.stage())
        assertEquals(BlankKind.HoleCountZero, r.kind)
        assertEquals(2, r.zeroCount)
        assertEquals("compound", r.reason)
    }

    @Test
    fun `three zeros degrade as compound`() {
        val h = host()
        val r = h.classify(0, 0, 0, 9L)
        assertEquals(MedgeblankStage.Degraded, h.stage())
        assertEquals(BlankKind.PageWidthZero, r.kind)
        assertEquals(3, r.zeroCount)
        assertEquals("compound", r.reason)
    }

    @Test
    fun `negative page width reports failed`() {
        val h = host()
        val r = h.classify(-1, 6, 10, 10L)
        assertEquals(MedgeblankStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `negative hole count reports failed`() {
        val h = host()
        val r = h.classify(800, -2, 10, 10L)
        assertEquals(MedgeblankStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `negative seal width reports failed`() {
        val h = host()
        val r = h.classify(800, 6, -3, 10L)
        assertEquals(MedgeblankStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `empty state copy key is non empty`() {
        val h = host()
        val r = h.classify(0, 6, 10, 3L)
        assertTrue(r.copyKey.isNotEmpty())
        assertTrue(r.suggestion.isNotEmpty())
    }

    @Test
    fun `page width suggestion matches copy key`() {
        val h = host()
        val r = h.classify(0, 6, 10, 3L)
        assertEquals("medge.blank.page_width_zero", r.copyKey)
        assertEquals("请先填入页面宽度再核算切边尺寸", r.suggestion)
    }

    @Test
    fun `stats count ready degraded empty failed`() {
        val h = host()
        h.classify(800, 6, 10, 1L)
        h.classify(0, 0, 10, 2L)
        h.classify(0, 6, 10, 3L)
        h.classify(-1, 6, 10, 4L)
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
        h.classify(800, 6, 10, 100L)
        h.accept(MedgeblankEvent.Reset)
        assertEquals(MedgeblankStage.Empty, h.stage())
        assertEquals(BlankKind.None, h.state().kind)
        assertEquals("", h.state().copyKey)
        assertEquals(0, h.state().zeroCount)
    }

    @Test
    fun `accept classify event routes to classify`() {
        val h = host()
        val event = MedgeblankEvent.Classify(800, 0, 10, 7L)
        val r = h.accept(event)
        assertEquals(MedgeblankStage.Empty, h.stage())
        assertEquals(BlankKind.HoleCountZero, r.kind)
        assertEquals(7L, r.nowMs)
    }

    @Test
    fun `page and seal zeros degrade with page primary`() {
        val h = host()
        val r = h.classify(0, 6, 0, 5L)
        assertEquals(MedgeblankStage.Degraded, h.stage())
        assertEquals(BlankKind.PageWidthZero, r.kind)
        assertEquals(2, r.zeroCount)
    }

    @Test
    fun `single empty state records matching kind subtotal`() {
        val h = host()
        h.classify(0, 6, 10, 1L)
        h.classify(800, 0, 10, 2L)
        h.classify(800, 6, 0, 3L)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["pageZero"])
        assertEquals(1L, snap["holeZero"])
        assertEquals(1L, snap["sealZero"])
        assertEquals(0L, snap["compound"])
        assertEquals(0L, snap["negativeInput"])
    }
}
