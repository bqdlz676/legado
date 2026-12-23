package io.legado.app.core.reading.gauge.tick

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TickRange] / [TickPlace] / [TickDensity] / [TickSnap] 单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：内缩钳制不超总长、非有限进度回落 0、端点含等号、
 * 密度上限保护、极短条退化首尾两点、吸附阈值内外分流、空刻度表原样返回。
 */
class GaugeTickTest {

    private val range = TickRange.of(100.0, 10.0, 10.0)

    @Test
    fun `内缩之和超总长时尾端被钳到余量`() {
        val r = TickRange.of(100.0, 80.0, 80.0)
        assertEquals(80.0, r.insetStartPx, 1e-9)
        assertEquals(20.0, r.insetEndPx, 1e-9)
        assertEquals(0.0, r.innerLengthPx, 1e-9)
    }

    @Test
    fun `负内缩与负总长钳到 0`() {
        val r = TickRange.of(-10.0, -5.0, -3.0)
        assertEquals(0.0, r.lengthPx, 1e-9)
        assertEquals(0.0, r.insetStartPx, 1e-9)
        assertEquals(0.0, r.insetEndPx, 1e-9)
    }

    @Test
    fun `非有限进度回落 0 比值`() {
        assertEquals(TickPlace.place(0.0, range), TickPlace.place(Double.NaN, range), 1e-9)
        assertEquals(TickPlace.place(0.0, range), TickPlace.place(Double.POSITIVE_INFINITY, range), 1e-9)
        assertEquals(TickPlace.place(0.0, range), TickPlace.place(Double.NEGATIVE_INFINITY, range), 1e-9)
    }

    @Test
    fun `端点含等号 0 落左端 1 落右端`() {
        assertEquals(10.0, TickPlace.place(0.0, range), 1e-9)
        assertEquals(90.0, TickPlace.place(1.0, range), 1e-9)
    }

    @Test
    fun `越界比值钳回两端`() {
        assertEquals(90.0, TickPlace.place(1.5, range), 1e-9)
        assertEquals(10.0, TickPlace.place(-0.25, range), 1e-9)
    }

    @Test
    fun `密度条数受上限保护`() {
        val plan = TickDensity.plan(range, desired = 100, maxCount = 10)
        assertEquals(10, plan.count)
        assertEquals(10, plan.ticks.size)
        assertFalse(plan.degraded)
    }

    @Test
    fun `极短条退化为首尾两点`() {
        val short = TickRange.of(4.0, 0.0, 0.0)
        val plan = TickDensity.plan(short, desired = 20, maxCount = 32)
        assertTrue(plan.degraded)
        assertEquals(2, plan.ticks.size)
        assertEquals(0.0, plan.ticks[0], 1e-9)
        assertEquals(4.0, plan.ticks[1], 1e-9)
    }

    @Test
    fun `空量程退化两点且同位`() {
        val plan = TickDensity.plan(TickRange.Empty, desired = 20, maxCount = 32)
        assertTrue(plan.degraded)
        assertEquals(plan.ticks[0], plan.ticks[1], 1e-9)
    }

    @Test
    fun `阈值内吸附到最近刻度`() {
        val snapped = TickSnap.snap(102.0, listOf(100.0, 200.0), 3.0)
        assertEquals(100.0, snapped, 1e-9)
    }

    @Test
    fun `阈值外保留原位`() {
        val kept = TickSnap.snap(105.0, listOf(100.0, 200.0), 3.0)
        assertEquals(105.0, kept, 1e-9)
    }

    @Test
    fun `空刻度表原样返回入参`() {
        assertEquals(50.0, TickSnap.snap(50.0, emptyList(), 4.0), 1e-9)
    }

    @Test
    fun `正反映射往返一致`() {
        val px = TickPlace.place(0.3, range)
        assertEquals(0.3, TickPlace.ratioAt(px, range), 1e-9)
    }

    @Test
    fun `非有限像素不落在条内`() {
        assertFalse(range.contains(Double.NaN))
        assertFalse(range.contains(Double.POSITIVE_INFINITY))
        assertTrue(range.contains(50.0))
    }
}
