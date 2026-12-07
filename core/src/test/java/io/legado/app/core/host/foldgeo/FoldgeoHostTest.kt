package io.legado.app.core.host.foldgeo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折角几何单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FoldgeoHostTest {

    @Test
    fun `fresh host starts empty with zero geometry`() {
        val h = FoldgeoHost()
        assertEquals(FoldgeoStage.Empty, h.stage)
        assertEquals(0, h.state.pageW)
        assertEquals(0, h.state.pageH)
        assertEquals(0, h.state.side)
        assertEquals(0, h.state.visibleW)
        assertEquals(0, h.state.visibleH)
        assertFalse(h.state.coversText)
    }

    @Test
    fun `set page seeds ready with zero side`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetPage(300, 400, 1000L))
        assertEquals(FoldgeoStage.Ready, h.stage)
        assertEquals(300, h.state.pageW)
        assertEquals(400, h.state.pageH)
        assertEquals(0, h.state.side)
    }

    @Test
    fun `set side produces corner triangle vertices`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldgeoEvent.SetSide(40, 1001L))
        assertEquals(0, h.state.triangle.a.x)
        assertEquals(0, h.state.triangle.a.y)
        assertEquals(40, h.state.triangle.b.x)
        assertEquals(0, h.state.triangle.b.y)
        assertEquals(0, h.state.triangle.c.x)
        assertEquals(40, h.state.triangle.c.y)
    }

    @Test
    fun `visible area is page minus side`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldgeoEvent.SetSide(40, 1001L))
        assertEquals(260, h.state.visibleW)
        assertEquals(360, h.state.visibleH)
    }

    @Test
    fun `small side does not cover text`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldgeoEvent.SetSide(10, 1001L))
        assertFalse(h.state.coversText)
    }

    @Test
    fun `side above cover threshold covers text`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldgeoEvent.SetSide(20, 1001L))
        assertTrue(h.state.coversText)
    }

    @Test
    fun `side beyond short side clamps and degrades`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldgeoEvent.SetSide(500, 1001L))
        assertEquals(300, h.state.side)
        assertEquals(0, h.state.visibleW)
        assertEquals(100, h.state.visibleH)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(FoldgeoStage.Degraded, h.stage)
        assertEquals(FoldgeoMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `negative side enters failed and later events are rejected`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldgeoEvent.SetSide(-5, 1001L))
        assertEquals(FoldgeoStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        h.dispatch(FoldgeoEvent.SetSide(40, 1002L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FoldgeoMark.REJECTED, h.lastMark)
    }

    @Test
    fun `zero page lands empty and counts empty`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetPage(0, 400, 1000L))
        assertEquals(FoldgeoStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(FoldgeoMark.EMPTY, h.lastMark)
    }

    @Test
    fun `negative page enters failed`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetPage(-1, 400, 1000L))
        assertEquals(FoldgeoStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(FoldgeoMark.INVALID, h.lastMark)
    }

    @Test
    fun `set side before page known is rejected and stays empty`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetSide(40, 1001L))
        assertEquals(FoldgeoStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.state.visibleW)
    }

    @Test
    fun `repeated same side is idempotent`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldgeoEvent.SetSide(40, 1001L))
        h.dispatch(FoldgeoEvent.SetSide(40, 1002L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(FoldgeoMark.IDEMPOTENT, h.lastMark)
        assertEquals(40, h.state.side)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldgeoEvent.SetSide(40, 1001L))
        h.dispatch(FoldgeoEvent.Reset)
        assertEquals(FoldgeoStage.Empty, h.stage)
        assertEquals(0, h.state.side)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(FoldgeoMark.RESET, h.lastMark)
    }

    @Test
    fun `clamped triangle vertices follow clamped side`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldgeoEvent.SetSide(500, 1001L))
        assertEquals(300, h.state.triangle.b.x)
        assertEquals(300, h.state.triangle.c.y)
    }

    @Test
    fun `cover text false when visible area vanishes`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldgeoEvent.SetSide(300, 1001L))
        assertEquals(0, h.state.visibleW)
        assertFalse(h.state.coversText)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldgeoEvent.SetSide(500, 1001L))
        h.dispatch(FoldgeoEvent.SetSide(500, 1002L))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = FoldgeoStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
