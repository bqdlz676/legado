package io.legado.app.core.host.foldsnap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折角吸附单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FoldsnapHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = FoldsnapHost()
        assertEquals(FoldsnapStage.Empty, h.stage)
        assertEquals(SnapCorner.TL, h.state.corner)
        assertEquals(0, h.state.snapDist)
        assertFalse(h.state.flip)
    }

    @Test
    fun `set page lands ready`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(300, 400, 1000L))
        assertEquals(FoldsnapStage.Ready, h.stage)
    }

    @Test
    fun `drag near top left snaps to tl with distance`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldsnapEvent.SetDrag(20, 30, 1001L))
        assertEquals(SnapCorner.TL, h.state.corner)
        assertEquals(50, h.state.snapDist)
    }

    @Test
    fun `drag near top right snaps to tr`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldsnapEvent.SetDrag(280, 20, 1001L))
        assertEquals(SnapCorner.TR, h.state.corner)
        assertEquals(40, h.state.snapDist)
    }

    @Test
    fun `drag near bottom left snaps to bl`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldsnapEvent.SetDrag(20, 380, 1001L))
        assertEquals(SnapCorner.BL, h.state.corner)
        assertEquals(40, h.state.snapDist)
    }

    @Test
    fun `drag near bottom right snaps to br`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldsnapEvent.SetDrag(290, 390, 1001L))
        assertEquals(SnapCorner.BR, h.state.corner)
        assertEquals(20, h.state.snapDist)
    }

    @Test
    fun `drag beyond bounds clamps and degrades`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldsnapEvent.SetDrag(-10, 50, 1001L))
        assertEquals(0, h.state.dragX)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(FoldsnapStage.Degraded, h.stage)
        assertEquals(FoldsnapMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `drag past sixty percent triggers page flip`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldsnapEvent.SetDrag(200, 100, 1001L))
        assertEquals(66, h.state.progressPct)
        assertTrue(h.state.flip)
    }

    @Test
    fun `drag below sixty percent does not flip`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldsnapEvent.SetDrag(100, 100, 1001L))
        assertEquals(33, h.state.progressPct)
        assertFalse(h.state.flip)
    }

    @Test
    fun `zero page lands empty`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(0, 400, 1000L))
        assertEquals(FoldsnapStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.state.progressPct)
    }

    @Test
    fun `negative page enters failed`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(-1, 400, 1000L))
        assertEquals(FoldsnapStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(FoldsnapMark.INVALID, h.lastMark)
    }

    @Test
    fun `drag before page known is rejected as empty`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetDrag(20, 30, 1001L))
        assertEquals(FoldsnapStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `repeated drag is idempotent`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldsnapEvent.SetDrag(20, 30, 1001L))
        h.dispatch(FoldsnapEvent.SetDrag(20, 30, 1002L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(FoldsnapMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldsnapEvent.SetDrag(200, 100, 1001L))
        h.dispatch(FoldsnapEvent.Reset)
        assertEquals(FoldsnapStage.Empty, h.stage)
        assertFalse(h.state.flip)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `equal distance tie breaks to tl`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(100, 100, 1000L))
        h.dispatch(FoldsnapEvent.SetDrag(50, 50, 1001L))
        assertEquals(SnapCorner.TL, h.state.corner)
        assertEquals(100, h.state.snapDist)
    }

    @Test
    fun `snapshot counters and empty baseline all zero`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldsnapEvent.SetDrag(-10, 50, 1001L))
        h.dispatch(FoldsnapEvent.SetDrag(-10, 50, 1002L))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = FoldsnapStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `翻折阈边界纵向取大右下夹紧恰边界不夹`() {
        val below = FoldsnapHost()
        below.dispatch(FoldsnapEvent.SetPage(300, 400, 1L))
        below.dispatch(FoldsnapEvent.SetDrag(179, 0, 2L))
        assertEquals(59, below.state.progressPct)
        assertFalse(below.state.flip)
        val at = FoldsnapHost()
        at.dispatch(FoldsnapEvent.SetPage(300, 400, 1L))
        at.dispatch(FoldsnapEvent.SetDrag(180, 0, 2L))
        assertEquals(60, at.state.progressPct)
        assertTrue(at.state.flip)

        val vertical = FoldsnapHost()
        vertical.dispatch(FoldsnapEvent.SetPage(300, 400, 1L))
        vertical.dispatch(FoldsnapEvent.SetDrag(0, 320, 2L))
        assertEquals(80, vertical.state.progressPct)
        assertTrue(vertical.state.flip)

        val cornerClamp = FoldsnapHost()
        cornerClamp.dispatch(FoldsnapEvent.SetPage(300, 400, 1L))
        cornerClamp.dispatch(FoldsnapEvent.SetDrag(999, 999, 2L))
        assertEquals(300, cornerClamp.state.dragX)
        assertEquals(400, cornerClamp.state.dragY)
        assertEquals(1, cornerClamp.stats.clampedCount)

        val exactEdge = FoldsnapHost()
        exactEdge.dispatch(FoldsnapEvent.SetPage(300, 400, 1L))
        exactEdge.dispatch(FoldsnapEvent.SetDrag(300, 400, 2L))
        assertEquals(0, exactEdge.stats.clampedCount)
        assertEquals(SnapCorner.BR, exactEdge.state.corner)
    }

    @Test
    fun `综合批次分桶计数复位保留统计与时刻回带`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldsnapEvent.SetDrag(20, 30, 1001L))
        h.dispatch(FoldsnapEvent.SetDrag(20, 30, 1002L))
        h.dispatch(FoldsnapEvent.SetDrag(-10, 50, 1003L))
        h.dispatch(FoldsnapEvent.SetDrag(999, 999, 1004L))
        h.dispatch(FoldsnapEvent.SetPage(-1, 400, 1005L))
        h.dispatch(FoldsnapEvent.SetDrag(5, 5, 1006L))
        val s = h.stats
        assertEquals(7, s.eventTotal)
        assertEquals(1, s.rejectedCount)
        assertEquals(2, s.clampedCount)
        assertEquals(0, s.emptyCount)
        assertEquals(1, s.idempotentCount)
        assertEquals(4, s.successCount)
        assertEquals(1, s.failedCount)
        // SetPage(-1) fail 进 Failed 态（Host.kt:94-95），其后 SetDrag reject 不回带（:116-118）；末次合法打点=1004
        assertEquals(1004L, s.lastSeenMs)

        h.dispatch(FoldsnapEvent.Reset)
        assertEquals(7, h.stats.eventTotal)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(FoldsnapStage.Empty, h.stage)
    }

    /** 同一拖拽重复触发：第二次走幂等支，不重复累计成功记账。 */
    @Test
    fun `repeated identical drag does not repeat success bookkeeping`() {
        val h = FoldsnapHost()
        h.dispatch(FoldsnapEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldsnapEvent.SetDrag(20, 30, 1001L))
        // 依同件多数用例口径：success 计被接受并改了结果的事件（SetPage 与首条 SetDrag 各计 1）；末条幂等早退不重复计。
        assertEquals(2, h.stats.successCount)
        h.dispatch(FoldsnapEvent.SetDrag(20, 30, 1002L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(FoldsnapMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }
}
