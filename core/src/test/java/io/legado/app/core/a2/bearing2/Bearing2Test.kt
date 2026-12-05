package io.legado.app.core.a2.bearing2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bearing2 三件（Rhumb / Arrow / BearingStats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：正北 0°、顺时针为正、[0,360)；磁差越界 ±30° 判 invalid
 * 钳制标 clamped；角度差按最短弧 ±180° 归一标 wrapped；正北向上、屏幕 y 向下；
 * 零长标 zeroLen 取向上。每条用例标注「改坏哪条规则会让它红」。
 */
class Bearing2Test {

    /** 正常：磁方位正北、磁差零，真北仍为 0°。 */
    @Test
    fun zeroVariationKeepsNorth() {
        val result = RhumbConverter.trueBearing(0.0, 0.0)
        assertEquals(0.0, result.trueBearing, 1e-9)
        assertFalse(result.invalid)
        assertFalse(result.clamped)
        assertFalse(result.wrapped)
    }

    /** 正常：磁方位 90° 东偏 10°，合成真方位 100°。 */
    @Test
    fun eastVariationAddsClockwise() {
        val result = RhumbConverter.trueBearing(90.0, 10.0)
        assertEquals(100.0, result.trueBearing, 1e-9)
        assertEquals(10.0, result.appliedVariation, 1e-9)
    }

    /** 正常：西偏为负，磁方位 100° 减 10° 得 90°。 */
    @Test
    fun westVariationSubtracts() {
        val result = RhumbConverter.trueBearing(100.0, -10.0)
        assertEquals(90.0, result.trueBearing, 1e-9)
    }

    /** 非法输入：磁差 +40° 越界，判 invalid 并钳到 +30° 标 clamped。 */
    @Test
    fun positiveVariationOutOfRangeIsClamped() {
        val result = RhumbConverter.trueBearing(90.0, 40.0)
        assertTrue(result.invalid)
        assertTrue(result.clamped)
        assertEquals(30.0, result.appliedVariation, 1e-9)
        assertEquals(120.0, result.trueBearing, 1e-9)
    }

    /** 非法输入：磁差 -40° 越界，钳到 -30°。 */
    @Test
    fun negativeVariationOutOfRangeIsClamped() {
        val result = RhumbConverter.trueBearing(90.0, -40.0)
        assertTrue(result.invalid)
        assertEquals(-30.0, result.appliedVariation, 1e-9)
        assertEquals(60.0, result.trueBearing, 1e-9)
    }

    /** 越界：合成角 370° 包回 10°，标 wrapped。 */
    @Test
    fun compositeAngleWrapsAround() {
        val result = RhumbConverter.trueBearing(350.0, 20.0)
        assertTrue(result.wrapped)
        assertEquals(10.0, result.trueBearing, 1e-9)
    }

    /** 正常：10° 到 350° 走最短弧为 -20°（逆时针），原始差值 340° 标 wrapped。 */
    @Test
    fun shortestArcGoesCounterClockwise() {
        val arc = RhumbConverter.shortestArc(10.0, 350.0)
        assertEquals(-20.0, arc.arc, 1e-9)
        assertTrue(arc.wrapped)
    }

    /** 正常：350° 到 10° 最短弧为 +20°（顺时针），不越半周。 */
    @Test
    fun shortestArcGoesClockwiseAcrossZero() {
        val arc = RhumbConverter.shortestArc(350.0, 10.0)
        assertEquals(20.0, arc.arc, 1e-9)
        // 原始差值 -340 超出 [-180,180)，按最短弧归一，标 wrapped（与 10→350 对称）。
        assertTrue(arc.wrapped)
    }

    /** 正常：四正位箭头分量——北向上、东向右、南向下、西向左。 */
    @Test
    fun cardinalArrowsMatchCanvasAxes() {
        val north = ArrowMapper.fromBearing(0.0)
        assertEquals(0.0, north.x, 1e-9)
        assertEquals(-1.0, north.y, 1e-9)
        val east = ArrowMapper.fromBearing(90.0)
        assertEquals(1.0, east.x, 1e-9)
        assertEquals(0.0, east.y, 1e-9)
        val south = ArrowMapper.fromBearing(180.0)
        assertEquals(0.0, south.x, 1e-9)
        assertEquals(1.0, south.y, 1e-9)
        val west = ArrowMapper.fromBearing(270.0)
        assertEquals(-1.0, west.x, 1e-9)
        assertEquals(0.0, west.y, 1e-9)
    }

    /** 边界：零长度向量标 zeroLen，兜底取向上，不产生 NaN。 */
    @Test
    fun zeroVectorFallsBackToUp() {
        val arrow = ArrowMapper.fromVector(0.0, 0.0)
        assertTrue(arrow.zeroLen)
        assertEquals(0.0, arrow.x, 1e-9)
        assertEquals(-1.0, arrow.y, 1e-9)
    }

    /** 正常：非零向量归一为单位向量（3,4 → 0.6,0.8）。 */
    @Test
    fun nonZeroVectorNormalizes() {
        val arrow = ArrowMapper.fromVector(3.0, 4.0)
        assertFalse(arrow.zeroLen)
        assertEquals(0.6, arrow.x, 1e-9)
        assertEquals(0.8, arrow.y, 1e-9)
    }

    /** 正常：画像累计 clamped/wrapped/zeroLen/invalid，平均磁差与主朝向正确。 */
    @Test
    fun statsAccumulatesMarksAndHeading() {
        val recorder = BearingStatsRecorder()
        val ok = RhumbConverter.trueBearing(0.0, 10.0)
        val bad = RhumbConverter.trueBearing(0.0, -40.0)
        recorder.record(ok, ArrowMapper.fromBearing(ok.trueBearing))
        recorder.record(bad, ArrowMapper.fromVector(0.0, 0.0))
        val stats = recorder.snapshot()
        assertEquals(2, stats.convertCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.zeroLenCount)
        // 实际磁差 10 与 -30 平均 -10
        assertEquals(-10.0, stats.avgVariation, 1e-9)
        assertEquals(0, stats.mainHeading)
    }

    /** 边界：空基线计数归零、主朝向空、磁差 0。 */
    @Test
    fun emptyBaselineIsAllZero() {
        val empty = BearingStats.Empty
        assertEquals(0L, empty.convertCount)
        assertEquals(0.0, empty.avgVariation, 1e-9)
        assertEquals(null, empty.mainHeading)
    }
}
