package io.legado.app.core.host.frameline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版心压线位单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FrameLineHostTest {

    @Test
    fun `fresh host starts empty with zero frame`() {
        val h = FrameLineHost()
        assertEquals(FrameLineStage.Empty, h.stage)
        assertEquals(0, h.state.pageW)
        assertEquals(0, h.state.pageH)
        assertEquals(0, h.state.innerW)
        assertEquals(0, h.state.innerH)
        assertFalse(h.state.shrink)
    }

    @Test
    fun `normal page computes inner frame and margins`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(300, 200, 20, 1000L))
        assertEquals(FrameLineStage.Ready, h.stage)
        assertEquals(260, h.state.innerW)
        assertEquals(160, h.state.innerH)
        assertEquals(20, h.state.marginSide)
        assertEquals(20, h.state.marginTop)
        assertFalse(h.state.shrink)
    }

    @Test
    fun `inner width subtracts twice the inset`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(320, 200, 30, 1000L))
        assertEquals(260, h.state.innerW)
        assertEquals(140, h.state.innerH)
    }

    @Test
    fun `inner height subtracts twice the inset`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(300, 240, 30, 1000L))
        assertEquals(240, h.state.innerW)
        assertEquals(180, h.state.innerH)
    }

    @Test
    fun `narrow inset below threshold marks shrink degraded`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(300, 200, 8, 1000L))
        assertEquals(FrameLineStage.Degraded, h.stage)
        assertTrue(h.state.shrink)
        assertEquals(284, h.state.innerW)
        assertEquals(184, h.state.innerH)
        assertEquals(FrameLineMark.SHRINK, h.lastMark)
        assertEquals(1, h.stats.shrinkCount)
    }

    @Test
    fun `inset at threshold twelve does not shrink`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(300, 200, 12, 1000L))
        assertEquals(FrameLineStage.Ready, h.stage)
        assertFalse(h.state.shrink)
        assertEquals(276, h.state.innerW)
        assertEquals(176, h.state.innerH)
    }

    @Test
    fun `inset eleven shrinks`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(300, 200, 11, 1000L))
        assertTrue(h.state.shrink)
        assertEquals(FrameLineStage.Degraded, h.stage)
    }

    @Test
    fun `negative page width enters failed`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(-1, 200, 10, 1000L))
        assertEquals(FrameLineStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(FrameLineMark.INVALID, h.lastMark)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative page height enters failed`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(300, -2, 10, 1000L))
        assertEquals(FrameLineStage.Failed, h.stage)
    }

    @Test
    fun `negative inset enters failed`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(300, 200, -1, 1000L))
        assertEquals(FrameLineStage.Failed, h.stage)
    }

    @Test
    fun `inset too large leaves no inner frame and fails`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(20, 200, 15, 1000L))
        assertEquals(FrameLineStage.Failed, h.stage)
        assertEquals(0, h.state.innerW)
        assertTrue(h.reason.contains("innerW"))
    }

    @Test
    fun `zero width with positive inset fails because inner frame nonpositive`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(0, 200, 10, 1000L))
        assertEquals(FrameLineStage.Failed, h.stage)
    }

    @Test
    fun `repeated same geometry is idempotent`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(300, 200, 20, 1000L))
        h.dispatch(FrameLineEvent.SetPage(300, 200, 20, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(FrameLineMark.IDEMPOTENT, h.lastMark)
        assertEquals(260, h.state.innerW)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(300, 200, 20, 1000L))
        h.dispatch(FrameLineEvent.Reset)
        assertEquals(FrameLineStage.Empty, h.stage)
        assertEquals(0, h.state.pageW)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(FrameLineMark.RESET, h.lastMark)
    }

    @Test
    fun `failed later events are rejected`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(300, -1, 10, 1000L))
        h.dispatch(FrameLineEvent.SetPage(300, 200, 10, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FrameLineMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(300, 200, 8, 1000L))
        h.dispatch(FrameLineEvent.SetPage(300, 200, 8, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["shrinkCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = FrameLineStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `内框恰余一边为合法边界内框为零失败`() {
        val one = FrameLineHost()
        one.dispatch(FrameLineEvent.SetPage(21, 201, 10, 1000L))
        // inset=10 < MIN_MARGIN=12 判需缩版心（Host.kt:117）→ Degraded（:149）；innerW=1 仍合法
        assertEquals(FrameLineStage.Degraded, one.stage)
        assertEquals(1, one.state.innerW)

        val zero = FrameLineHost()
        zero.dispatch(FrameLineEvent.SetPage(20, 200, 10, 1000L))
        assertEquals(FrameLineStage.Failed, zero.stage)
        assertEquals(0, zero.state.innerW)
    }

    @Test
    fun `综合批次缩版心幂等失败拒收计数时刻回查`() {
        val h = FrameLineHost()
        h.dispatch(FrameLineEvent.SetPage(300, 200, 20, 1000L))
        h.dispatch(FrameLineEvent.SetPage(300, 200, 8, 1001L))
        h.dispatch(FrameLineEvent.SetPage(300, 200, 8, 1002L))
        h.dispatch(FrameLineEvent.SetPage(300, -1, 10, 1003L))
        h.dispatch(FrameLineEvent.SetPage(300, 200, 10, 1004L))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(2, s.successCount)
        assertEquals(1, s.shrinkCount)
        assertEquals(1, s.idempotentCount)
        assertEquals(1, s.failedCount)
        assertEquals(1, s.rejectedCount)
        assertEquals(1002L, s.lastSeenMs)

        h.dispatch(FrameLineEvent.Reset)
        assertEquals(5, h.stats.eventTotal)
        assertEquals(FrameLineStage.Empty, h.stage)
    }
}
