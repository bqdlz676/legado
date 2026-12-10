package io.legado.app.core.a2.edges2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * edges2 三件（Stroke / Coverage / EdgesStats）纯 JVM 单测。
 *
 * 断言回源生产件口径：三种对齐的外溢距离折算；线宽非法兜底 1；覆盖率按有符号
 * 距离求 1px 带宽比例，非有限坐标兜底 0，越界钳制标 clamped。
 */
class Edges2Test {

    /** 正常：内对齐全部吃在图形内，无外溢。 */
    @Test
    fun insideAlignNoOverflow() {
        val result = Stroke.outline(10.0, 10.0, 4.0, StrokeAlign.INSIDE)
        assertFalse(result.outside)
        assertEquals(0.0, result.overflow, 1e-9)
        assertFalse(result.invalid)
    }

    /** 正常：中对齐骑在边界上，外溢半宽。 */
    @Test
    fun centerAlignOverflowHalfWidth() {
        val result = Stroke.outline(10.0, 10.0, 6.0, StrokeAlign.CENTER)
        assertTrue(result.outside)
        assertEquals(3.0, result.overflow, 1e-9)
    }

    /** 正常：外对齐整宽溢出图形边界。 */
    @Test
    fun outsideAlignOverflowFullWidth() {
        val result = Stroke.outline(10.0, 10.0, 4.0, StrokeAlign.OUTSIDE)
        assertTrue(result.outside)
        assertEquals(4.0, result.overflow, 1e-9)
    }

    /** 非法：线宽 ≤0 判 invalid，兜底取 1。 */
    @Test
    fun nonPositiveWidthInvalidToOne() {
        val result = Stroke.outline(10.0, 10.0, 0.0, StrokeAlign.INSIDE)
        assertTrue(result.invalid)
        assertEquals(1.0, result.width, 1e-9)
    }

    /** 非法：NaN 线宽判 invalid，兜底取 1。 */
    @Test
    fun nanWidthInvalidToOne() {
        val result = Stroke.outline(10.0, 10.0, Double.NaN, StrokeAlign.CENTER)
        assertTrue(result.invalid)
        assertEquals(1.0, result.width, 1e-9)
    }

    /** 正常：贴线点覆盖率恰为 0.5。 */
    @Test
    fun onLineCoverageHalf() {
        val result = Coverage.segmentCoverage(5.0, 0.0, 0.0, 0.0, 10.0, 0.0)
        assertEquals(0.5, result.coverage, 1e-9)
        assertFalse(result.clamped)
    }

    /** 正常：线段内侧近点覆盖率 >0.5。 */
    @Test
    fun innerSideCoverageAboveHalf() {
        val result = Coverage.segmentCoverage(5.0, -0.25, 0.0, 0.0, 10.0, 0.0)
        assertEquals(0.75, result.coverage, 1e-9)
    }

    /** 正常：线段外侧近点覆盖率 <0.5。 */
    @Test
    fun outerSideCoverageBelowHalf() {
        val result = Coverage.segmentCoverage(5.0, 0.25, 0.0, 0.0, 10.0, 0.0)
        assertEquals(0.25, result.coverage, 1e-9)
    }

    /** 边界：远离线段的点覆盖率归 0。 */
    @Test
    fun farPointCoverageZero() {
        val result = Coverage.segmentCoverage(5.0, 10.0, 0.0, 0.0, 10.0, 0.0)
        assertEquals(0.0, result.coverage, 1e-9)
    }

    /** 非法：入参坐标非有限，覆盖率兜底 0 标 invalid。 */
    @Test
    fun nonFiniteCoordinateInvalid() {
        val result = Coverage.segmentCoverage(Double.NaN, 0.0, 0.0, 0.0, 10.0, 0.0)
        assertTrue(result.invalid)
        assertEquals(0.0, result.coverage, 1e-9)
    }

    /** 边界：原始覆盖率 >1 钳到 1 并标 clamped。 */
    @Test
    fun coverageAboveOneClamped() {
        val result = Coverage.segmentCoverage(0.0, -1.0, 0.0, 0.0, 10.0, 0.0)
        assertTrue(result.clamped)
        assertEquals(1.0, result.coverage, 1e-9)
    }

    /** 边界：原始覆盖率 <0 钳到 0 并标 clamped。 */
    @Test
    fun coverageBelowZeroClamped() {
        val result = Coverage.segmentCoverage(0.0, 1.0, 0.0, 0.0, 10.0, 0.0)
        assertTrue(result.clamped)
        assertEquals(0.0, result.coverage, 1e-9)
    }

    /** 对账：描边分流 outside/invalid，线宽均值与覆盖率均值各自可核。 */
    @Test
    fun statsReconcileStrokeAndCoverage() {
        val recorder = EdgesStatsRecorder()
        recorder.recordStroke(Stroke.outline(10.0, 10.0, 4.0, StrokeAlign.INSIDE))
        recorder.recordStroke(Stroke.outline(10.0, 10.0, 6.0, StrokeAlign.CENTER))
        recorder.recordCoverage(Coverage.segmentCoverage(5.0, -0.25, 0.0, 0.0, 10.0, 0.0))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.strokeCount)
        assertEquals(1L, stats.outsideCount)
        assertEquals(0L, stats.invalidCount)
        assertEquals(5.0, stats.averageWidth, 1e-9)
        assertEquals(0.75, stats.averageCoverage, 1e-9)
    }

    /** 兜底：空基线各项归零、均值为 0。 */
    @Test
    fun emptyBaselineIsZeroed() {
        val stats = EdgesStatsRecorder().snapshot()
        assertEquals(EdgesStats.Empty, stats)
        assertEquals(0.0, stats.averageWidth, 1e-9)
        assertEquals(0.0, stats.averageCoverage, 1e-9)
    }
}
