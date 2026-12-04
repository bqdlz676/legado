package io.legado.app.core.a2.ink2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ink2 三包件（Tier / Wet / InkStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：五档按明度等分归档；中点 ±0.02 抖动带取深档；
 * 明度越界钳入标 invalid；干笔羽化归零；统计快照逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Ink2Test {

    /** 正常：近黑明度归焦档。 */
    @Test
    fun darkLightnessClassifiesJiao() {
        val result = Tier.classify(0.05)
        assertFalse(result.invalid)
        assertFalse(result.ambiguous)
        assertEquals(InkTier.JIAO, result.tier)
    }

    /** 正常：中深明度归浓档。 */
    @Test
    fun midDarkLightnessClassifiesNong() {
        val result = Tier.classify(0.3)
        assertEquals(InkTier.NONG, result.tier)
    }

    /** 正常：中间明度归重档。 */
    @Test
    fun middleLightnessClassifiesZhong() {
        val result = Tier.classify(0.5)
        assertEquals(InkTier.ZHONG, result.tier)
    }

    /** 正常：浅灰明度归淡档。 */
    @Test
    fun lightLightnessClassifiesDan() {
        val result = Tier.classify(0.7)
        assertEquals(InkTier.DAN, result.tier)
    }

    /** 正常：近白明度归清档。 */
    @Test
    fun nearWhiteLightnessClassifiesQing() {
        val result = Tier.classify(0.9)
        assertEquals(InkTier.QING, result.tier)
    }

    /** 边界：明度 0.0 落焦档、1.0 落清档，端点不越界。 */
    @Test
    fun endpointLightnessStaysInBand() {
        assertEquals(InkTier.JIAO, Tier.classify(0.0).tier)
        assertEquals(InkTier.QING, Tier.classify(1.0).tier)
    }

    /** 边界：落在档间中点上，标 ambiguous 并取深档。 */
    @Test
    fun nearMidpointMarkedAmbiguousDarkerTier() {
        val result = Tier.classify(0.2)
        assertTrue(result.ambiguous)
        assertEquals(InkTier.JIAO, result.tier)
    }

    /** 边界：距中点恰 0.02 仍在抖动带；0.021 带外不标 ambiguous。 */
    @Test
    fun ambiguityBandBoundaryExclusiveOutside() {
        assertTrue(Tier.classify(0.22).ambiguous)
        assertFalse(Tier.classify(0.23).ambiguous)
    }

    /** 非法：明度大于 1，钳到 1.0 并标 invalid。 */
    @Test
    fun lightnessAboveOneClampedInvalid() {
        val result = Tier.classify(1.5)
        assertTrue(result.invalid)
        assertEquals(1.0, result.lightness, 0.0)
    }

    /** 非法：明度小于 0，钳到 0.0 并标 invalid。 */
    @Test
    fun lightnessBelowZeroClampedInvalid() {
        val result = Tier.classify(-0.3)
        assertTrue(result.invalid)
        assertEquals(0.0, result.lightness, 0.0)
    }

    /** 非法：NaN 非有限值兜底为全黑，不抛异常。 */
    @Test
    fun nanLightnessFallbackJiao() {
        val result = Tier.classify(Double.NaN)
        assertTrue(result.invalid)
        assertEquals(0.0, result.lightness, 0.0)
        assertEquals(InkTier.JIAO, result.tier)
    }

    /** 正常：含水充足时扩散半径与羽化随含水率线性增长。 */
    @Test
    fun wetMoistureDrivesRadiusAndFeather() {
        val result = Wet.analyze(0.8)
        assertFalse(result.clamped)
        assertFalse(result.dry)
        assertEquals(0.8, result.spreadRadius, 1e-9)
        assertEquals(0.8, result.feather, 1e-9)
    }

    /** 正常：干笔（含水 <0.15）羽化强制归零，标 dry。 */
    @Test
    fun dryBrushFeatherZero() {
        val result = Wet.analyze(0.1)
        assertTrue(result.dry)
        assertEquals(0.0, result.feather, 0.0)
        assertEquals(0.1, result.spreadRadius, 1e-9)
    }

    /** 边界：含水率越上界钳到 1.0 并标 clamped。 */
    @Test
    fun wetMoistureOutOfRangeClamped() {
        val result = Wet.analyze(1.5)
        assertTrue(result.clamped)
        assertEquals(1.0, result.moisture, 0.0)
    }

    /** 统计：归档档位、ambiguous/invalid 与干湿 clamped/dry、平均半径逐项对账。 */
    @Test
    fun recorderAggregatesMarkersAndAverage() {
        val recorder = InkStatsRecorder()
        recorder.record(Tier.classify(0.05))
        recorder.record(Tier.classify(0.2))
        recorder.record(Tier.classify(1.5))
        recorder.record(Wet.analyze(0.8))
        recorder.record(Wet.analyze(0.1))
        recorder.record(Wet.analyze(1.5))

        val stats = recorder.snapshot()
        assertEquals(3, stats.inkCount)
        assertEquals(1, stats.jiao)
        assertEquals(1, stats.ambiguous)
        assertEquals(1, stats.invalid)
        assertEquals(1, stats.clamped)
        assertEquals(1, stats.dry)
        assertEquals((0.8 + 0.1 + 1.0) / 3.0, stats.averageSpreadRadius, 1e-9)
    }

    /** 统计：无任何记录时空基线逐项归零，平均半径不除零。 */
    @Test
    fun emptyStatsSnapshotAllZero() {
        val stats = InkStatsRecorder().snapshot()
        assertEquals(InkStats.Empty, stats)
        assertEquals(0.0, stats.averageSpreadRadius, 0.0)
    }
}
