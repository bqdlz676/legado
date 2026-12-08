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

    @Test
    fun `遮字阈值边界十五十六短边为高负高失败后设页驳回`() {
        val coverEdge = FoldgeoHost()
        coverEdge.dispatch(FoldgeoEvent.SetPage(300, 400, 1L))
        coverEdge.dispatch(FoldgeoEvent.SetSide(15, 1L))
        assertFalse(coverEdge.state.coversText)
        coverEdge.dispatch(FoldgeoEvent.SetSide(16, 2L))
        assertTrue(coverEdge.state.coversText)

        val shortHeight = FoldgeoHost()
        shortHeight.dispatch(FoldgeoEvent.SetPage(400, 300, 1L))
        shortHeight.dispatch(FoldgeoEvent.SetSide(500, 2L))
        assertEquals(300, shortHeight.state.side)
        assertEquals(100, shortHeight.state.visibleW)
        assertEquals(0, shortHeight.state.visibleH)

        val negH = FoldgeoHost()
        negH.dispatch(FoldgeoEvent.SetPage(300, -1, 1L))
        assertEquals(FoldgeoStage.Failed, negH.stage)

        val pageAfterFail = FoldgeoHost()
        pageAfterFail.dispatch(FoldgeoEvent.SetPage(300, 400, 1L))
        pageAfterFail.dispatch(FoldgeoEvent.SetSide(-5, 2L))
        pageAfterFail.dispatch(FoldgeoEvent.SetPage(320, 410, 3L))
        assertEquals(FoldgeoStage.Failed, pageAfterFail.stage)
        assertEquals(1, pageAfterFail.stats.rejectedCount)
    }

    @Test
    fun `综合批次计数幂等改回与时刻回带`() {
        val h = FoldgeoHost()
        h.dispatch(FoldgeoEvent.SetPage(300, 400, 1000L))
        h.dispatch(FoldgeoEvent.SetSide(40, 1001L))
        h.dispatch(FoldgeoEvent.SetSide(40, 1002L))
        h.dispatch(FoldgeoEvent.SetSide(500, 1003L))
        h.dispatch(FoldgeoEvent.SetSide(20, 1004L))
        h.dispatch(FoldgeoEvent.SetSide(-5, 1005L))
        val s = h.stats
        assertEquals(6, s.eventTotal)
        assertEquals(0, s.rejectedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(0, s.emptyCount)
        assertEquals(1, s.idempotentCount)
        assertEquals(4, s.successCount)
        assertEquals(1, s.failedCount)
        // rawSide=-5 非法走 fail 提前返回（Host.kt:120-123），不更新 lastSeenMs；末次合法打点=1004
        assertEquals(1004L, s.lastSeenMs)

        h.dispatch(FoldgeoEvent.Reset)
        assertEquals(6, h.stats.eventTotal)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(FoldgeoStage.Empty, h.stage)
    }
}
