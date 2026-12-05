package io.legado.app.core.a2.hillshade2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * hillshade2 三件（Slope / Shade / ShadeStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：梯度由相邻高差合成；平地标 flat 坡向记 0；
 * 梯度非有限值判 invalid 归 0；入射角超 90° 标 backlit 取最低亮度；
 * 光源方位角越界归一到 0..360 标 wrapped；统计计算次数、四类边界计数、
 * 平均亮度与亮暗比。每条用例标注改坏哪条规则会红。
 */
class Hillshade2Test {

    /** 正常：水平高差合成梯度，坡向朝 +x 记 0°。 */
    @Test
    fun horizontalGradientAspectZero() {
        val s = Slope.compute(left = 0.0, right = 2.0, up = 1.0, down = 1.0)
        assertFalse(s.invalid)
        assertFalse(s.flat)
        assertEquals(2.0, s.gradient, 1e-9)
        assertEquals(0.0, s.aspect, 1e-9)
    }

    /** 正常：垂直高差合成梯度，坡向朝 +y 记 90°。 */
    @Test
    fun verticalGradientAspectNinety() {
        val s = Slope.compute(left = 1.0, right = 1.0, up = 0.0, down = 2.0)
        assertEquals(2.0, s.gradient, 1e-9)
        assertEquals(90.0, s.aspect, 1e-9)
    }

    /** 边界：四邻等高判平地，坡向记 0，不给无定义的朝向。 */
    @Test
    fun flatGroundAspectZero() {
        val s = Slope.compute(3.0, 3.0, 3.0, 3.0)
        assertTrue(s.flat)
        assertEquals(0.0, s.gradient, 1e-9)
        assertEquals(0.0, s.aspect, 1e-9)
        assertFalse(s.invalid)
    }

    /** 非法：任一邻高非有限值判 invalid，梯度坡向归 0。 */
    @Test
    fun nonFiniteNeighborIsInvalid() {
        val s = Slope.compute(Double.NaN, 2.0, 1.0, 1.0)
        assertTrue(s.invalid)
        assertEquals(0.0, s.gradient, 1e-9)
        assertEquals(0.0, s.aspect, 1e-9)
    }

    /** 正常：平地接天顶方向光，亮度为 sin(高度角)，不背光。 */
    @Test
    fun flatGroundLitBySky() {
        val shade = Shade.shade(gradient = 0.0, aspectDeg = 0.0, azimuthDeg = 0.0, altitudeDeg = 45.0)
        assertFalse(shade.backlit)
        assertFalse(shade.wrapped)
        assertEquals(Math.sin(Math.toRadians(45.0)), shade.brightness, 1e-9)
    }

    /** 正常：方位角 400° 归一到 40°，标 wrapped；亮度与 40° 直射口径一致。 */
    @Test
    fun azimuthAbove360Wrapped() {
        val a = Shade.shade(gradient = 1.0, aspectDeg = 40.0, azimuthDeg = 400.0, altitudeDeg = 30.0)
        val b = Shade.shade(gradient = 1.0, aspectDeg = 40.0, azimuthDeg = 40.0, altitudeDeg = 30.0)
        assertTrue(a.wrapped)
        assertFalse(b.wrapped)
        assertEquals(b.brightness, a.brightness, 1e-9)
    }

    /** 边界：负方位角模 360 归一，标 wrapped。 */
    @Test
    fun negativeAzimuthWrapped() {
        val shade = Shade.shade(gradient = 0.0, aspectDeg = 0.0, azimuthDeg = -20.0, altitudeDeg = 45.0)
        assertTrue(shade.wrapped)
        assertFalse(shade.backlit)
    }

    /** 正常：坡面背对光源、入射角超 90°，标 backlit，亮度压到最低 0。 */
    @Test
    fun backlitTakesMinimumBrightness() {
        val shade = Shade.shade(
            gradient = 10.0,
            aspectDeg = 0.0,
            azimuthDeg = 180.0,
            altitudeDeg = 10.0,
        )
        assertTrue(shade.backlit)
        assertEquals(0.0, shade.brightness, 1e-9)
    }

    /** 非法：光源角非有限值返 Empty 兜底，亮度取 0。 */
    @Test
    fun nonFiniteLightReturnsEmpty() {
        val shade = Shade.shade(1.0, 0.0, Double.POSITIVE_INFINITY, 45.0)
        assertEquals(0.0, shade.brightness, 1e-9)
    }

    /** 对账：有效格计入计算次数，平地、背光、方位归一分别累计。 */
    @Test
    fun statsCountEventsSeparately() {
        val recorder = ShadeStatsRecorder()
        val flat = Slope.compute(1.0, 1.0, 1.0, 1.0)
        val flatShade = Shade.shade(0.0, 0.0, 400.0, 45.0)
        val steep = Slope.compute(0.0, 10.0, 5.0, 5.0)
        val backShade = Shade.shade(steep.gradient, steep.aspect, 180.0, 10.0)
        recorder.record(flat, flatShade)
        recorder.record(steep, backShade)
        val s = recorder.snapshot()
        assertEquals(2L, s.computeCount)
        assertEquals(1L, s.flatCount)
        assertEquals(1L, s.backlitCount)
        assertEquals(1L, s.wrappedCount)
        assertEquals(0L, s.invalidCount)
    }

    /** 非法：坡度 invalid 不计入有效次数，只累计非法事件。 */
    @Test
    fun invalidSlopeNotCountedAsValid() {
        val recorder = ShadeStatsRecorder()
        val bad = Slope.compute(Double.NaN, 1.0, 1.0, 1.0)
        recorder.record(bad, ShadeResult.Empty)
        val s = recorder.snapshot()
        assertEquals(0L, s.computeCount)
        assertEquals(1L, s.invalidCount)
    }

    /** 对账：平均亮度按有效格摊；最暗近似 0 时亮暗比取 0 不除零。 */
    @Test
    fun statsAverageAndPeakRatio() {
        val recorder = ShadeStatsRecorder()
        recorder.record(Slope.compute(1.0, 1.0, 1.0, 1.0), Shade.shade(0.0, 0.0, 0.0, 90.0))
        recorder.record(Slope.compute(0.0, 10.0, 5.0, 5.0), Shade.shade(10.0, 0.0, 180.0, 10.0))
        val s = recorder.snapshot()
        assertEquals(2L, s.computeCount)
        assertEquals(1.0, s.brightest, 1e-9)
        assertEquals(0.0, s.darkest, 1e-9)
        assertEquals(0.0, s.peakRatio, 1e-9)
        assertEquals(0.5, s.avgBrightness, 1e-9)
    }

    /** 对账：空基线各项归零，平均亮度空样本返 0 不除零。 */
    @Test
    fun emptyBaselineIsZeroed() {
        val s = ShadeStatsRecorder().snapshot()
        assertEquals(ShadeStats.Empty, s)
        assertEquals(0.0, s.avgBrightness, 1e-9)
        assertEquals(0.0, s.peakRatio, 1e-9)
    }
}
