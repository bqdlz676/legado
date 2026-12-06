package io.legado.app.core.map3ddeepen

import io.legado.app.core.map3ddeepen.cull.CullEngine
import io.legado.app.core.map3ddeepen.cull.CullItem
import io.legado.app.core.map3ddeepen.cull.CullReason
import io.legado.app.core.map3ddeepen.cull.CullRect
import io.legado.app.core.map3ddeepen.cull.CullSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * map3ddeepen/cull 纯计算单测（纯 JVM，只用 org.junit）。
 * 覆盖：点在内 / 贴边 / 在外、NaN / 无穷投影失效、整框在内、跨左右 / 下边界计入可见、
 * 整框在外剔除、四类计数归集对齐、空输入空摘要、负时间戳与空白 id 构造拒绝。
 */
class CullTest {

    private val viewport = CullRect.viewport(100.0, 100.0)

    private fun point(id: String, x: Double, y: Double) = CullItem(id, x, y, null, null)

    private fun box(id: String, x: Double, y: Double, w: Double, h: Double) =
        CullItem(id, x, y, w, h)

    @Test
    fun `point inside viewport is visible`() {
        val verdict = CullEngine.classify(point("a", 5.0, 5.0), viewport)
        assertTrue(verdict.visible)
        assertEquals(CullReason.INSIDE, verdict.reason)
        assertEquals("a", verdict.id)
    }

    @Test
    fun `point on edge counts visible`() {
        val verdict = CullEngine.classify(point("edge", 0.0, 50.0), viewport)
        assertTrue(verdict.visible)
        assertEquals(CullReason.INSIDE, verdict.reason)
    }

    @Test
    fun `point outside is culled`() {
        val verdict = CullEngine.classify(point("out", 150.0, 5.0), viewport)
        assertFalse(verdict.visible)
        assertEquals(CullReason.OUTSIDE_VIEWPORT, verdict.reason)
    }

    @Test
    fun `NaN projection is invalid and culled`() {
        val verdict = CullEngine.classify(point("nan", Double.NaN, 5.0), viewport)
        assertFalse(verdict.visible)
        assertEquals(CullReason.INVALID_PROJECTION, verdict.reason)
        val summary = CullSummary.from(listOf(verdict), nowMs = 10L)
        assertEquals(1, summary.invalidCount)
        assertEquals(1, summary.culledCount)
    }

    @Test
    fun `infinite projection is invalid`() {
        val verdict = CullEngine.classify(point("inf", 5.0, Double.POSITIVE_INFINITY), viewport)
        assertEquals(CullReason.INVALID_PROJECTION, verdict.reason)
        assertFalse(verdict.visible)
    }

    @Test
    fun `box fully inside stays inside`() {
        val verdict = CullEngine.classify(box("b", 10.0, 10.0, 20.0, 20.0), viewport)
        assertTrue(verdict.visible)
        assertEquals(CullReason.INSIDE, verdict.reason)
    }

    @Test
    fun `box straddling right edge stays visible`() {
        val verdict = CullEngine.classify(box("r", 90.0, 10.0, 20.0, 20.0), viewport)
        assertTrue(verdict.visible)
        assertEquals(CullReason.STRADDLES_EDGE, verdict.reason)
    }

    @Test
    fun `box straddling bottom edge stays visible`() {
        val verdict = CullEngine.classify(box("bot", 10.0, 90.0, 20.0, 20.0), viewport)
        assertTrue(verdict.visible)
        assertEquals(CullReason.STRADDLES_EDGE, verdict.reason)
    }

    @Test
    fun `box fully outside is culled`() {
        val verdict = CullEngine.classify(box("far", 150.0, 10.0, 20.0, 20.0), viewport)
        assertFalse(verdict.visible)
        assertEquals(CullReason.OUTSIDE_VIEWPORT, verdict.reason)
    }

    @Test
    fun `summary counts align with verdicts`() {
        val items = listOf(
            point("in1", 5.0, 5.0),
            point("in2", 50.0, 50.0),
            box("str", 90.0, 10.0, 20.0, 20.0),
            point("out", 150.0, 5.0),
            point("bad", Double.NaN, 5.0),
        )
        val summary = CullEngine.run(items, viewport, nowMs = 100L)
        assertEquals(5, summary.total)
        assertEquals(3, summary.visibleCount)
        assertEquals(2, summary.culledCount)
        assertEquals(1, summary.straddleCount)
        assertEquals(1, summary.invalidCount)
        assertEquals(100L, summary.recordedAtMs)
    }

    @Test
    fun `empty input yields empty summary`() {
        val summary = CullEngine.run(emptyList(), viewport, nowMs = 7L)
        assertEquals(0, summary.total)
        assertEquals(0, summary.visibleCount)
        assertEquals(0, summary.culledCount)
        assertEquals(0, summary.straddleCount)
        assertEquals(0, summary.invalidCount)
        assertTrue(summary.verdicts.isEmpty())
        assertEquals(7L, summary.recordedAtMs)
    }

    @Test
    fun `negative timestamp is rejected`() {
        assertThrows(IllegalArgumentException::class.java) { CullSummary.empty(-1L) }
    }

    @Test
    fun `viewport rect helper anchors at origin`() {
        val rect = CullRect.viewport(100.0, 80.0)
        assertEquals(0.0, rect.x, 1e-9)
        assertEquals(0.0, rect.y, 1e-9)
        assertEquals(100.0, rect.right, 1e-9)
        assertEquals(80.0, rect.bottom, 1e-9)
    }

    @Test
    fun `blank item id is rejected`() {
        assertThrows(IllegalArgumentException::class.java) { point("  ", 1.0, 1.0) }
    }
}
