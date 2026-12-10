package io.legado.app.core.a2.candle2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * candle2 三件（Flicker / Shadow / CandleStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：抖动幅度 0..1 越界钳制标 clamped；幅度 0 标 steady；
 * 光源距遮挡物为 0 判 invalid 取最小距 1；投影超出画布标 offscreen 裁剪；
 * 画像收口 steady/clamped/offscreen/invalid 计数、平均抖动幅度与平均投影长度。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Candle2Test {

    /** 正常：幅度 0.5 采样，亮度落在 0..1，未恒定、未越界。 */
    @Test
    fun normalFlickerBrightnessInRange() {
        val flicker = Flicker.sample(0.5, 0.0)
        assertFalse(flicker.steady)
        assertFalse(flicker.clamped)
        assertEquals(0.5, flicker.amplitude, 1e-9)
        assertTrue(flicker.brightness in 0.0..1.0)
    }

    /** 正常：t=0 三频叠加亮度可按公式复算。 */
    @Test
    fun brightnessMatchesWaveformAtZero() {
        val flicker = Flicker.sample(0.5, 0.0)
        val osc = 0.3 * Math.sin(Math.PI / 3)
        val expected = 0.75 + 0.25 * osc
        assertEquals(expected, flicker.brightness, 1e-9)
    }

    /** 边界：幅度 0 标 steady 恒定光，亮度恒为满亮。 */
    @Test
    fun zeroAmplitudeIsSteady() {
        val flicker = Flicker.sample(0.0, 0.3)
        assertTrue(flicker.steady)
        assertEquals(1.0, flicker.brightness, 1e-9)
    }

    /** 边界：幅度 1.0 贴上限，不标 clamped。 */
    @Test
    fun amplitudeAtOneIsNotClamped() {
        val flicker = Flicker.sample(1.0, 0.2)
        assertFalse(flicker.clamped)
        assertEquals(1.0, flicker.amplitude, 1e-9)
    }

    /** 非法输入：幅度 1.5 越上界钳到 1.0，幅度 −0.2 越下界钳到 0.0，均标 clamped。 */
    @Test
    fun amplitudeOutOfRangeIsClamped() {
        val high = Flicker.sample(1.5, 0.2)
        val low = Flicker.sample(-0.2, 0.2)
        assertTrue(high.clamped)
        assertTrue(low.clamped)
        assertEquals(1.0, high.amplitude, 1e-9)
        assertEquals(0.0, low.amplitude, 1e-9)
    }

    /** 正常：同一时刻两次采样亮度一致（确定性可回放）。 */
    @Test
    fun flickerIsDeterministic() {
        val first = Flicker.sample(0.4, 0.7).brightness
        val second = Flicker.sample(0.4, 0.7).brightness
        assertEquals(first, second, 1e-12)
    }

    /** 正常：光源在原点、遮挡体在 x=3，投影沿 x 正向拉长，不出画布。 */
    @Test
    fun normalShadowPointsAwayFromLight() {
        val shadow = Shadow.cast(0.0, 0.0, 3.0, 0.0, 100.0, 100.0)
        assertFalse(shadow.invalid)
        assertFalse(shadow.offscreen)
        assertEquals(2.0 / 3.0, shadow.length, 1e-9)
        assertEquals(2.0 / 3.0, shadow.offsetX, 1e-9)
        assertEquals(3.0 + 2.0 / 3.0, shadow.tipX, 1e-9)
    }

    /** 非法输入：光源与遮挡体重合判 invalid，取最小距 1 兜底，偏移记 0。 */
    @Test
    fun zeroDistanceIsInvalid() {
        val shadow = Shadow.cast(5.0, 5.0, 5.0, 5.0, 100.0, 100.0)
        assertTrue(shadow.invalid)
        assertEquals(0.0, shadow.offsetX, 1e-9)
        assertEquals(0.0, shadow.offsetY, 1e-9)
        assertEquals(Shadow.MIN_DISTANCE, shadow.length, 1e-9)
    }

    /** 边界：投影尖点落到画布左界之外，标 offscreen 并裁剪到边界内。 */
    @Test
    fun offscreenShadowIsCroppedToCanvas() {
        val shadow = Shadow.cast(2.0, 50.0, 1.0, 50.0, 100.0, 100.0)
        assertTrue(shadow.offscreen)
        assertEquals(0.0, shadow.tipX, 1e-9)
        assertEquals(50.0, shadow.tipY, 1e-9)
    }

    /** 正常：画像收口四路计数，平均投影长度只摊合法件。 */
    @Test
    fun statsAggregateCountsAndAverages() {
        val flickers = listOf(
            Flicker.sample(0.5, 0.0),
            Flicker.sample(0.0, 0.3),
            Flicker.sample(1.5, 0.2),
        )
        val shadows = listOf(
            Shadow.cast(0.0, 0.0, 3.0, 0.0, 100.0, 100.0),
            Shadow.cast(2.0, 50.0, 1.0, 50.0, 100.0, 100.0),
            Shadow.cast(5.0, 5.0, 5.0, 5.0, 100.0, 100.0),
        )
        val stats = CandleStatsBuilder.build(flickers, shadows)
        assertEquals(6, stats.sampleCount)
        assertEquals(1, stats.steadyCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.offscreenCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0.5, stats.averageJitter, 1e-9)
        assertEquals((2.0 / 3.0 + 2.0) / 2.0, stats.averageShadowLength, 1e-9)
    }

    /** 边界：全非法投影件时平均投影长度记 0，不做除零。 */
    @Test
    fun allInvalidShadowAverageIsZero() {
        val shadows = listOf(Shadow.cast(4.0, 4.0, 4.0, 4.0, 100.0, 100.0))
        val stats = CandleStatsBuilder.build(emptyList(), shadows)
        assertEquals(0.0, stats.averageShadowLength, 1e-9)
    }

    /** 边界：空清单画像归零，与空基线一致。 */
    @Test
    fun emptyStatsBaselineIsAllZero() {
        assertEquals(CandleStats.Empty, CandleStatsBuilder.build(emptyList(), emptyList()))
    }
}
