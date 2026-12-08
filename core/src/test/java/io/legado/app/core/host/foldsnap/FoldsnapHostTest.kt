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
}
