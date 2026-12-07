package io.legado.app.core.host.cpcbase

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 根据地多边形度量单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 口径：鞋带公式 Long 防溢出；面积 = 两倍面积 / 2；缩放面积 = 面积 · 千分比 / 1000。
 */
class CpcbaseHostTest {

    private fun measure(xs: List<Int>, ys: List<Int>, scale: Int, nowMs: Long = 0L): CpcbaseHost {
        val h = CpcbaseHost()
        h.dispatch(CpcbaseEvent.Measure(BasePolygon(xs, ys, scale, nowMs)))
        return h
    }

    private val squareX = listOf(0, 10, 10, 0)
    private val squareY = listOf(0, 0, 10, 10)

    @Test
    fun `initial host sits in empty placeholder`() {
        val h = CpcbaseHost()
        assertEquals(0, h.measure.pointCount)
        assertEquals(0L, h.measure.area)
        assertEquals(BaseStage.Empty, h.stage)
    }

    @Test
    fun `square shoelace area equals one hundred`() {
        val h = measure(squareX, squareY, 1000)
        assertEquals(200L, h.measure.area2)
        assertEquals(100L, h.measure.area)
        assertEquals(BaseStage.Ready::class, h.stage::class)
    }

    @Test
    fun `square bounding box spans full extent`() {
        val h = measure(squareX, squareY, 1000)
        assertEquals(0, h.measure.minX)
        assertEquals(0, h.measure.minY)
        assertEquals(10, h.measure.maxX)
        assertEquals(10, h.measure.maxY)
    }

    @Test
    fun `square centroid lands at center`() {
        val h = measure(squareX, squareY, 1000)
        assertEquals(5, h.measure.centerX)
        assertEquals(5, h.measure.centerY)
    }

    @Test
    fun `full permille keeps area unchanged`() {
        val h = measure(squareX, squareY, 1000)
        assertEquals(100L, h.measure.scaledArea)
    }

    @Test
    fun `half permille halves the area`() {
        val h = measure(squareX, squareY, 500)
        assertEquals(50L, h.measure.scaledArea)
    }

    @Test
    fun `triangle shoelace area equals fifty`() {
        val h = measure(listOf(0, 10, 0), listOf(0, 0, 10), 1000)
        assertEquals(100L, h.measure.area2)
        assertEquals(50L, h.measure.area)
        assertEquals(3, h.measure.pointCount)
    }

    @Test
    fun `triangle centroid averages vertices`() {
        val h = measure(listOf(0, 10, 0), listOf(0, 0, 10), 1000)
        assertEquals(3, h.measure.centerX)
        assertEquals(3, h.measure.centerY)
    }

    @Test
    fun `degenerate line polygon degrades to zero area`() {
        val h = measure(listOf(0, 5, 10), listOf(0, 5, 10), 1000)
        assertEquals(0L, h.measure.area)
        assertEquals(BaseStage.Degraded::class, h.stage::class)
        assertEquals(BaseMark.DEGENERATE, h.lastMark)
    }

    @Test
    fun `zero width polygon degrades`() {
        val h = measure(listOf(0, 0, 0), listOf(0, 5, 10), 1000)
        assertEquals(0, h.measure.maxX - h.measure.minX)
        assertEquals(BaseStage.Degraded::class, h.stage::class)
    }

    @Test
    fun `mismatched axis lengths fail`() {
        val h = measure(listOf(0, 10, 10, 0), listOf(0, 0, 10), 1000)
        assertEquals(BaseStage.Failed::class, h.stage::class)
        assertEquals(CpcbaseHost.REASON_MISMATCH, h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `empty polygon settles empty`() {
        val h = measure(emptyList(), emptyList(), 1000)
        assertEquals(BaseStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `two points fail as too few`() {
        val h = measure(listOf(0, 10), listOf(0, 10), 1000)
        assertEquals(CpcbaseHost.REASON_TOO_FEW, h.reason)
        assertEquals(BaseMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative permille fails`() {
        val h = measure(squareX, squareY, -1)
        assertEquals(CpcbaseHost.REASON_SCALE, h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `permille above thousand fails`() {
        val h = measure(squareX, squareY, 1001)
        assertEquals(CpcbaseHost.REASON_SCALE, h.reason)
    }

    @Test
    fun `large square stays long without overflow`() {
        val h = measure(listOf(0, 1000, 1000, 0), listOf(0, 0, 1000, 1000), 1000)
        assertEquals(2_000_000L, h.measure.area2)
        assertEquals(1_000_000L, h.measure.area)
        assertEquals(1_000_000L, h.measure.scaledArea)
    }

    @Test
    fun `closed ring repeating last vertex keeps area`() {
        val h = measure(
            listOf(0, 10, 10, 0, 0),
            listOf(0, 0, 10, 10, 0),
            1000,
        )
        assertEquals(100L, h.measure.area)
        assertEquals(5, h.measure.pointCount)
    }

    @Test
    fun `point total and area total accumulate`() {
        val h = CpcbaseHost()
        h.dispatch(CpcbaseEvent.Measure(BasePolygon(squareX, squareY, 1000, 0L)))
        h.dispatch(CpcbaseEvent.Measure(BasePolygon(squareX, squareY, 1000, 0L)))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(8, h.stats.pointTotal)
        assertEquals(200L, h.stats.areaTotal)
    }

    @Test
    fun `reset returns to empty placeholder`() {
        val h = measure(squareX, squareY, 1000)
        h.dispatch(CpcbaseEvent.Reset)
        assertEquals(BaseStage.Empty, h.stage)
        assertEquals(0L, h.measure.area)
    }

    @Test
    fun `now ms passes through on failed stage`() {
        val h = measure(listOf(0, 10), listOf(0, 10), 1000, 1733500000000L)
        val failed = h.stage as BaseStage.Failed
        assertEquals(1733500000000L, failed.nowMs)
    }
}
