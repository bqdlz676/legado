package io.legado.app.core.host.foliocrease

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折线避让单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CreaseHostTest {

    @Test
    fun `fresh host starts empty with zero snapshot`() {
        val h = CreaseHost()
        assertEquals(CreaseStage.Empty, h.stage)
        assertEquals(0, h.state.sheetW)
        assertEquals(0, h.state.bodyW)
        assertFalse(h.state.cutByCrease)
        assertEquals(0, h.state.offsetPx)
        assertEquals(0, h.state.suggestedShift)
    }

    @Test
    fun `crease outside body does not cut`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(300, 20, 80, 260, 1000L))
        assertEquals(CreaseStage.Ready, h.stage)
        assertEquals(180, h.state.bodyW)
        assertFalse(h.state.cutByCrease)
        assertEquals(0, h.state.offsetPx)
        assertEquals(0, h.state.suggestedShift)
    }

    @Test
    fun `crease inside body cuts`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(300, 150, 80, 260, 1000L))
        assertTrue(h.state.cutByCrease)
    }

    @Test
    fun `crease on left boundary does not cut`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(300, 80, 80, 260, 1000L))
        assertFalse(h.state.cutByCrease)
    }

    @Test
    fun `crease on right boundary does not cut`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(300, 260, 80, 260, 1000L))
        assertFalse(h.state.cutByCrease)
    }

    @Test
    fun `left nearer gap yields leftward shift`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(300, 130, 100, 200, 1000L))
        assertTrue(h.state.cutByCrease)
        assertEquals(30, h.state.offsetPx)
        assertEquals(-31, h.state.suggestedShift)
    }

    @Test
    fun `right nearer gap yields rightward shift`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(300, 180, 100, 200, 1000L))
        assertEquals(20, h.state.offsetPx)
        assertEquals(21, h.state.suggestedShift)
    }

    @Test
    fun `equal gaps default to left side`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(300, 150, 100, 200, 1000L))
        assertEquals(50, h.state.offsetPx)
        assertEquals(-51, h.state.suggestedShift)
    }

    @Test
    fun `crease beyond sheet clamps and degrades`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(300, 350, 80, 260, 1000L))
        assertEquals(300, h.state.creaseX)
        assertEquals(CreaseStage.Degraded, h.stage)
        assertEquals(CreaseMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `left boundary greater than right enters failed`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(300, 150, 200, 100, 1000L))
        assertEquals(CreaseStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `right boundary beyond sheet enters failed`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(300, 150, 80, 320, 1000L))
        assertEquals(CreaseStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `negative coordinate enters failed`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(-1, 150, 80, 260, 1000L))
        assertEquals(CreaseStage.Failed, h.stage)
        assertEquals(CreaseMark.INVALID, h.lastMark)
    }

    @Test
    fun `zero sheet width lands empty`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(0, 150, 80, 260, 1000L))
        assertEquals(CreaseStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(CreaseMark.EMPTY, h.lastMark)
    }

    @Test
    fun `zero body width lands empty`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(300, 150, 100, 100, 1000L))
        assertEquals(CreaseStage.Empty, h.stage)
        assertEquals(0, h.state.bodyW)
    }

    @Test
    fun `repeated same spec is idempotent`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(300, 150, 100, 200, 1000L))
        h.dispatch(CreaseEvent.SetCrease(300, 150, 100, 200, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(CreaseMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(300, 150, 100, 200, 1000L))
        h.dispatch(CreaseEvent.Reset)
        assertEquals(CreaseStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(CreaseMark.RESET, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(300, 350, 80, 260, 1000L))
        h.dispatch(CreaseEvent.SetCrease(300, 350, 80, 260, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = CreaseStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `负折线负左界负右界进失败夹紧折线落右界`() {
        val negCrease = CreaseHost()
        negCrease.dispatch(CreaseEvent.SetCrease(300, -1, 80, 260, 1L))
        assertEquals(CreaseStage.Failed, negCrease.stage)
        val negL = CreaseHost()
        negL.dispatch(CreaseEvent.SetCrease(300, 150, -1, 260, 1L))
        assertEquals(CreaseStage.Failed, negL.stage)
        val negR = CreaseHost()
        negR.dispatch(CreaseEvent.SetCrease(300, 150, 80, -1, 1L))
        assertEquals(CreaseStage.Failed, negR.stage)

        val clamped = CreaseHost()
        clamped.dispatch(CreaseEvent.SetCrease(300, 400, 80, 260, 1L))
        assertEquals(300, clamped.state.creaseX)
        assertFalse(clamped.state.cutByCrease)
    }

    @Test
    fun `综合批次分桶计数复位保留统计与时刻回带`() {
        val h = CreaseHost()
        h.dispatch(CreaseEvent.SetCrease(300, 150, 100, 200, 1000L))
        h.dispatch(CreaseEvent.SetCrease(300, 20, 80, 260, 1001L))
        h.dispatch(CreaseEvent.SetCrease(300, 350, 80, 260, 1002L))
        h.dispatch(CreaseEvent.SetCrease(300, 150, 100, 100, 1003L))
        h.dispatch(CreaseEvent.SetCrease(300, 150, 200, 100, 1004L))
        h.dispatch(CreaseEvent.SetCrease(300, 150, 100, 200, 1005L))
        val s = h.stats
        assertEquals(6, s.eventTotal)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.emptyCount)
        assertEquals(0, s.idempotentCount)
        assertEquals(3, s.successCount)
        assertEquals(1, s.failedCount)
        // rawL=200>rawR=100 fail 不回带（Host.kt:111-113），其后 Failed 态 reject 不回带；末次合法打点=1003
        assertEquals(1003L, s.lastSeenMs)

        h.dispatch(CreaseEvent.Reset)
        assertEquals(6, h.stats.eventTotal)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(CreaseStage.Empty, h.stage)
    }
}
