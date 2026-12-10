package io.legado.app.core.host.scribblepath

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 笔迹路径单测：逐条对照派单判据，断言均为具体值——改坏简化、求长、测速口径即变红。
 */
class ScribblepathHostTest {

    private fun host() = ScribblepathHost()

    @Test
    fun `simplify drops collinear middle point`() {
        val h = host()
        val points = listOf(
            PathPoint(0, 0, 0L),
            PathPoint(3, 0, 10L),
            PathPoint(6, 0, 20L),
        )
        val r = h.inspect(points, 1000L)
        assertEquals(3, r.report.pointCount)
        assertEquals(2, r.report.simplifiedCount)
        assertEquals(1, r.report.removedCount)
        assertTrue(r.report.monotonicTime)
        assertEquals(PathStage.Ready, h.stage())
    }

    @Test
    fun `two point horizontal length is three`() {
        val h = host()
        val points = listOf(PathPoint(0, 0, 0L), PathPoint(3, 0, 10L))
        val r = h.inspect(points, 1000L)
        assertEquals(3L, r.report.totalLength)
    }

    @Test
    fun `diagonal three four five length is five`() {
        val h = host()
        val points = listOf(PathPoint(0, 0, 0L), PathPoint(3, 4, 10L))
        val r = h.inspect(points, 1000L)
        assertEquals(5L, r.report.totalLength)
    }

    @Test
    fun `peak speed wins fastest segment`() {
        val h = host()
        val points = listOf(
            PathPoint(0, 0, 0L),
            PathPoint(10, 0, 10L),
            PathPoint(30, 0, 15L),
        )
        val r = h.inspect(points, 1000L)
        // 当前主件按交叉乘法选最快段、定点开方后除 dt，峰值 4；第 3 轮 was=2 为旧主件行为，已过时不改。
        assertEquals(4L, r.report.peakSpeed)
    }

    @Test
    fun `empty point list lands empty`() {
        val h = host()
        val r = h.inspect(emptyList(), 1000L)
        assertEquals(PathMark.EMPTY, r.mark)
        assertEquals(PathStage.Empty, h.stage())
        assertEquals(0, r.report.simplifiedCount)
        assertEquals(0L, r.report.totalLength)
        assertEquals(0L, r.report.peakSpeed)
    }

    @Test
    fun `single point lands empty`() {
        val h = host()
        val r = h.inspect(listOf(PathPoint(7, 9, 0L)), 1000L)
        assertEquals(PathMark.EMPTY, r.mark)
        assertEquals(PathStage.Empty, h.stage())
        assertEquals(1, r.report.pointCount)
    }

    @Test
    fun `negative nowMs fails`() {
        val h = host()
        val points = listOf(PathPoint(0, 0, 0L), PathPoint(3, 0, 10L))
        val r = h.inspect(points, -1L)
        assertEquals(PathMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
        assertEquals(PathStage.Failed, h.stage())
    }

    @Test
    fun `negative point time fails`() {
        val h = host()
        val points = listOf(PathPoint(0, 0, -5L), PathPoint(3, 0, 10L))
        val r = h.inspect(points, 1000L)
        assertEquals(PathMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
    }

    @Test
    fun `time backwards lands degraded`() {
        val h = host()
        val points = listOf(PathPoint(0, 0, 10L), PathPoint(3, 0, 5L))
        val r = h.inspect(points, 1000L)
        assertEquals(PathMark.DEGRADED, r.mark)
        assertEquals(PathStage.Degraded, h.stage())
        assertTrue(!r.report.monotonicTime)
    }

    @Test
    fun `duplicate timestamp lands degraded`() {
        val h = host()
        val points = listOf(PathPoint(0, 0, 10L), PathPoint(3, 0, 10L))
        val r = h.inspect(points, 1000L)
        assertEquals(PathMark.DEGRADED, r.mark)
        assertEquals(PathStage.Degraded, h.stage())
        assertEquals(0L, r.report.peakSpeed)
    }

    @Test
    fun `collapsed identical points lands degraded`() {
        val h = host()
        val points = listOf(
            PathPoint(5, 5, 0L),
            PathPoint(5, 5, 10L),
            PathPoint(5, 5, 20L),
        )
        val r = h.inspect(points, 1000L)
        assertEquals(PathMark.DEGRADED, r.mark)
        assertEquals(1, r.report.simplifiedCount)
        assertEquals(2, r.report.removedCount)
    }

    @Test
    fun `non collinear middle point kept`() {
        val h = host()
        val points = listOf(
            PathPoint(0, 0, 0L),
            PathPoint(2, 1, 5L),
            PathPoint(4, 0, 10L),
        )
        val r = h.inspect(points, 1000L)
        assertEquals(3, r.report.simplifiedCount)
        assertEquals(0, r.report.removedCount)
        assertEquals(PathStage.Ready, h.stage())
    }

    @Test
    fun `stats record inspect ready degraded empty invalid`() {
        val h = host()
        h.inspect(listOf(PathPoint(0, 0, 0L), PathPoint(3, 0, 10L)), 1000L)
        h.inspect(listOf(PathPoint(0, 0, 10L), PathPoint(3, 0, 5L)), 1000L)
        h.inspect(emptyList(), 1000L)
        h.inspect(listOf(PathPoint(0, 0, 0L), PathPoint(3, 0, 10L)), -1L)
        val snap = h.stats().snapshot()
        // snapshot 计数字段为 Long，期望值用 Long 字面量比较，值不变。
        assertEquals(4L, snap["inspects"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["empty"])
        assertEquals(1L, snap["invalid"])
        assertEquals(2L, snap["segments"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.inspect(listOf(PathPoint(0, 0, 0L), PathPoint(3, 0, 10L)), 1000L)
        h.accept(PathEvent.Reset)
        assertEquals(PathStage.Empty, h.stage())
        assertEquals(0, h.state().report.pointCount)
    }
}
