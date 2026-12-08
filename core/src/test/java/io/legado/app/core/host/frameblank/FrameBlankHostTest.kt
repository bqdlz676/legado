package io.legado.app.core.host.frameblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压印边框空态单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FrameBlankHostTest {

    @Test
    fun `fresh host starts empty with none kind`() {
        val h = FrameBlankHost()
        assertEquals(FrameBlankStage.Empty, h.stage)
        assertEquals(BlankKind.None, h.state.kind)
        assertEquals("frame.blank.none", h.state.copyKey)
        assertEquals("", h.state.hint)
    }

    @Test
    fun `ready spec resolves to none kind with empty hint`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, 10, 2, 1000L))
        assertEquals(FrameBlankStage.Ready, h.stage)
        assertEquals(BlankKind.None, h.state.kind)
        assertEquals("frame.blank.none", h.state.copyKey)
        assertEquals("", h.state.hint)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `zero page width lands on page zero blank`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(0, 200, 10, 2, 1000L))
        assertEquals(FrameBlankStage.Empty, h.stage)
        assertEquals(BlankKind.PageZero, h.state.kind)
        assertEquals("frame.blank.pageZero", h.state.copyKey)
        assertEquals("请先载入版心尺寸", h.state.hint)
        assertEquals(FrameBlankMark.BLANK, h.lastMark)
    }

    @Test
    fun `zero page height lands on page zero blank`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(300, 0, 10, 2, 1000L))
        assertEquals(BlankKind.PageZero, h.state.kind)
        assertEquals("frame.blank.pageZero", h.state.copyKey)
    }

    @Test
    fun `negative inset lands on inset illegal blank`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, -1, 2, 1000L))
        assertEquals(FrameBlankStage.Empty, h.stage)
        assertEquals(BlankKind.InsetIllegal, h.state.kind)
        assertEquals("frame.blank.insetIllegal", h.state.copyKey)
        assertEquals("内距需为非负整数", h.state.hint)
    }

    @Test
    fun `zero stroke lands on stroke zero blank`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, 10, 0, 1000L))
        assertEquals(FrameBlankStage.Empty, h.stage)
        assertEquals(BlankKind.StrokeZero, h.state.kind)
        assertEquals("frame.blank.strokeZero", h.state.copyKey)
        assertEquals("请设定非零框线粗", h.state.hint)
    }

    @Test
    fun `negative page width enters failed`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(-1, 200, 10, 2, 1000L))
        assertEquals(FrameBlankStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(FrameBlankMark.INVALID, h.lastMark)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative page height enters failed`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(300, -2, 10, 2, 1000L))
        assertEquals(FrameBlankStage.Failed, h.stage)
    }

    @Test
    fun `negative stroke enters failed`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, 10, -3, 1000L))
        assertEquals(FrameBlankStage.Failed, h.stage)
    }

    @Test
    fun `page zero takes priority over inset illegal`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(0, 200, -1, 2, 1000L))
        assertEquals(BlankKind.PageZero, h.state.kind)
    }

    @Test
    fun `zero inset with valid others stays ready`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, 0, 2, 1000L))
        assertEquals(FrameBlankStage.Ready, h.stage)
        assertEquals(BlankKind.None, h.state.kind)
    }

    @Test
    fun `repeated same spec is idempotent`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, 10, 2, 1000L))
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, 10, 2, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(FrameBlankMark.IDEMPOTENT, h.lastMark)
        assertEquals(BlankKind.None, h.state.kind)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, 10, 2, 1000L))
        h.dispatch(FrameBlankEvent.Reset)
        assertEquals(FrameBlankStage.Empty, h.stage)
        assertEquals(0, h.state.pageW)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(FrameBlankMark.RESET, h.lastMark)
    }

    @Test
    fun `failed later events are rejected`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(-1, 200, 10, 2, 1000L))
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, 10, 2, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FrameBlankMark.REJECTED, h.lastMark)
    }

    @Test
    fun `blank count increments only on empty kinds`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, 10, 2, 1000L))
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, 10, 0, 1001L))
        assertEquals(1, h.stats.successCount)
        assertEquals(1, h.stats.blankCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(0, 200, 10, 2, 1000L))
        h.dispatch(FrameBlankEvent.SetBlank(0, 200, 10, 2, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["blankCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = FrameBlankStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `综合批次成功空态失败拒收计数时刻回查`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, 10, 2, 1000L))
        h.dispatch(FrameBlankEvent.SetBlank(0, 200, 10, 2, 1001L))
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, -1, 2, 1002L))
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, 10, 0, 1003L))
        h.dispatch(FrameBlankEvent.SetBlank(-1, 200, 10, 2, 1004L))
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, 10, 2, 1005L))
        val s = h.stats
        assertEquals(6, s.eventTotal)
        assertEquals(1, s.successCount)
        assertEquals(3, s.blankCount)
        assertEquals(1, s.failedCount)
        assertEquals(1, s.rejectedCount)
        assertEquals(0, s.idempotentCount)
        assertEquals(1003L, s.lastSeenMs)

        h.dispatch(FrameBlankEvent.Reset)
        assertEquals(6, h.stats.eventTotal)
        assertEquals(FrameBlankStage.Empty, h.stage)
    }

    @Test
    fun `内距非法优先于线粗零失败后面孔保留前态`() {
        val h = FrameBlankHost()
        h.dispatch(FrameBlankEvent.SetBlank(300, 200, -1, 0, 2000L))
        assertEquals(BlankKind.InsetIllegal, h.state.kind)

        val keep = FrameBlankHost()
        keep.dispatch(FrameBlankEvent.SetBlank(300, 200, 10, 2, 2001L))
        keep.dispatch(FrameBlankEvent.SetBlank(300, -2, 10, 2, 2002L))
        assertEquals(FrameBlankStage.Failed, keep.stage)
        assertEquals(300, keep.state.pageW)
        assertEquals(10, keep.state.inset)
    }
}
