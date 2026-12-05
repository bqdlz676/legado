package io.legado.app.core.a2.starmag2

import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * starmag2 三件（Mag / Size / MagStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：亮度按 2.512 等差幂换算；星等 <-1.5 或 >7 钳制标 clamped；
 * 非有限判 invalid；缩放 <1e-3 标 invisible 半径记 0；半径超上限标 capped；
 * 画像计数、平均亮度与最亮星等对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Starmag2Test {

    /** 正常：6 等为肉眼极限基准，相对亮度 1.0。 */
    @Test
    fun magnitudeSixIsUnitBrightness() {
        val r = Mag.resolve(6.0)
        assertFalse(r.invalid)
        assertFalse(r.clamped)
        assertEquals(1.0, r.brightness, 1e-12)
    }

    /** 正常：0 等亮度 = 2.512^6，比 6 等亮两个 Pogson 五倍档。 */
    @Test
    fun magnitudeZeroIsBrighterThanLimit() {
        val r = Mag.resolve(0.0)
        val expected = Mag.POGSON_RATIO.pow(6.0)
        assertEquals(expected, r.brightness, 1e-9)
        assertTrue(r.brightness > 100.0)
    }

    /** 边界：端点 -1.5 与 7.0 均合法，不标 clamped。 */
    @Test
    fun endpointMagnitudesStayValid() {
        val low = Mag.resolve(-1.5)
        val high = Mag.resolve(7.0)
        assertFalse(low.clamped)
        assertFalse(high.clamped)
        assertTrue(low.brightness > high.brightness)
    }

    /** 边界：暗于 7 等钳到 7.0，标 clamped。 */
    @Test
    fun overMagClampedToUpper() {
        val r = Mag.resolve(8.5)
        assertTrue(r.clamped)
        assertEquals(7.0, r.magnitude, 1e-12)
    }

    /** 边界：亮于 -1.5 钳到 -1.5，标 clamped。 */
    @Test
    fun underMagClampedToLower() {
        val r = Mag.resolve(-3.0)
        assertTrue(r.clamped)
        assertEquals(-1.5, r.magnitude, 1e-12)
    }

    /** 非法：星等 NaN 判 invalid，亮度归零。 */
    @Test
    fun nanMagnitudeIsInvalid() {
        val r = Mag.resolve(Double.NaN)
        assertTrue(r.invalid)
        assertEquals(0.0, r.brightness, 1e-12)
    }

    /** 非法：星等无穷大判 invalid。 */
    @Test
    fun infiniteMagnitudeIsInvalid() {
        val r = Mag.resolve(Double.NEGATIVE_INFINITY)
        assertTrue(r.invalid)
        assertFalse(r.clamped)
    }

    /** 正常：亮度 1、基准半径 2、缩放 1，半径 = 2。 */
    @Test
    fun normalRadiusFromBrightness() {
        val r = Size.radius(brightness = 1.0, scale = 1.0, baseRadius = 2.0, maxRadius = 10.0)
        assertFalse(r.invalid)
        assertFalse(r.capped)
        assertEquals(2.0, r.radius, 1e-12)
    }

    /** 边界：缩放 <1e-3 标 invisible，半径记 0，不走上限比较。 */
    @Test
    fun tinyScaleMarksInvisible() {
        val r = Size.radius(brightness = 8.0, scale = 1e-4, baseRadius = 2.0, maxRadius = 10.0)
        assertTrue(r.invisible)
        assertEquals(0.0, r.radius, 1e-12)
        assertFalse(r.capped)
    }

    /** 边界：亮星半径超上限钳到上限，标 capped。 */
    @Test
    fun oversizedRadiusCapped() {
        val r = Size.radius(brightness = 1000.0, scale = 1.0, baseRadius = 2.0, maxRadius = 3.0)
        assertTrue(r.capped)
        assertEquals(3.0, r.radius, 1e-12)
    }

    /** 非法：负亮度判 invalid，半径记 0。 */
    @Test
    fun negativeBrightnessIsInvalid() {
        val r = Size.radius(brightness = -1.0, scale = 1.0, baseRadius = 2.0, maxRadius = 10.0)
        assertTrue(r.invalid)
        assertEquals(0.0, r.radius, 1e-12)
    }

    /** 非法：基准半径为 0 判 invalid。 */
    @Test
    fun zeroBaseRadiusIsInvalid() {
        val r = Size.radius(brightness = 1.0, scale = 1.0, baseRadius = 0.0, maxRadius = 10.0)
        assertTrue(r.invalid)
    }

    /** 非法：半径上限为负判 invalid。 */
    @Test
    fun negativeMaxRadiusIsInvalid() {
        val r = Size.radius(brightness = 1.0, scale = 1.0, baseRadius = 2.0, maxRadius = -1.0)
        assertTrue(r.invalid)
    }

    /** 对账：有效换算计入平均亮度与最亮星等；invalid 换算不进均值。 */
    @Test
    fun statsAverageBrightnessAndBrightest() {
        val recorder = MagStatsRecorder()
        recorder.recordMagnitude(6.0, 1.0, clamped = false, invalid = false)
        recorder.recordMagnitude(0.0, Mag.POGSON_RATIO.pow(6.0), clamped = false, invalid = false)
        recorder.recordMagnitude(Double.NaN, 0.0, clamped = false, invalid = true)
        val s = recorder.snapshot()
        assertEquals(3L, s.conversionCount)
        assertEquals(1L, s.invalidCount)
        assertEquals((1.0 + Mag.POGSON_RATIO.pow(6.0)) / 2.0, s.avgBrightness, 1e-9)
        assertEquals(0.0, s.brightestMag!!, 1e-12)
    }

    /** 对账：半径回执的 invisible / capped / invalid 分别归集；空基线最亮星等 null。 */
    @Test
    fun statsSizeEventsAndEmptyBaseline() {
        val recorder = MagStatsRecorder()
        recorder.recordSize(invisible = true, capped = false, invalid = false)
        recorder.recordSize(invisible = false, capped = true, invalid = false)
        recorder.recordSize(invisible = false, capped = false, invalid = true)
        val s = recorder.snapshot()
        assertEquals(1L, s.invisibleCount)
        assertEquals(1L, s.cappedCount)
        assertEquals(1L, s.invalidCount)
        assertNull(MagStats.Empty.brightestMag)
        assertEquals(0.0, MagStats.Empty.avgBrightness, 1e-12)
    }
}
