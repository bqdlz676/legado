package io.legado.app.core.a2.daynight2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * daynight2 三包件（Phase / Blend / DayNightStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：交界时刻标 boundary 取后段；色温越界钳制标 clamped/invalid；
 * 高度角非有限判 invalid 归 0；统计快照与操作逐项对账。
 */
class DayNight2Test {

    /** 正常：清晨落黎明段，色温 3500K。 */
    @Test
    fun dawnPhase() {
        val result = PhaseOps.phaseAt(6.0)
        assertEquals(Phase.DAWN, result.phase)
        assertEquals(3500, result.kelvin)
        assertFalse(result.boundary)
        assertFalse(result.invalid)
    }

    /** 正常：正午落白昼段，色温 6500K。 */
    @Test
    fun dayPhase() {
        val result = PhaseOps.phaseAt(12.0)
        assertEquals(Phase.DAY, result.phase)
        assertEquals(6500, result.kelvin)
    }

    /** 正常：傍晚落黄昏段，色温 2800K。 */
    @Test
    fun duskPhase() {
        val result = PhaseOps.phaseAt(18.0)
        assertEquals(Phase.DUSK, result.phase)
        assertEquals(2800, result.kelvin)
    }

    /** 正常：深夜落夜段，色温 4200K。 */
    @Test
    fun nightPhase() {
        val result = PhaseOps.phaseAt(2.0)
        assertEquals(Phase.NIGHT, result.phase)
        assertEquals(4200, result.kelvin)
    }

    /** 边界：07:00 交界取后段白昼，标 boundary。 */
    @Test
    fun morningBoundaryTakesLaterPhase() {
        val result = PhaseOps.phaseAt(7.0)
        assertTrue(result.boundary)
        assertEquals(Phase.DAY, result.phase)
    }

    /** 边界：17:00 交界取后段黄昏；19:00 交界取后段夜。 */
    @Test
    fun eveningBoundariesTakeLaterPhase() {
        assertTrue(PhaseOps.phaseAt(17.0).boundary)
        assertEquals(Phase.DUSK, PhaseOps.phaseAt(17.0).phase)
        assertTrue(PhaseOps.phaseAt(19.0).boundary)
        assertEquals(Phase.NIGHT, PhaseOps.phaseAt(19.0).phase)
    }

    /** 非法线：负钟点按日取模归一，标 invalid，不空指针。 */
    @Test
    fun negativeHourNormalizedInvalid() {
        val result = PhaseOps.phaseAt(-3.0)
        assertTrue(result.invalid)
        assertEquals(Phase.NIGHT, result.phase)
    }

    /** 非法线：钟点非有限值判 invalid，兜底夜段。 */
    @Test
    fun nonFiniteHourIsInvalid() {
        val result = PhaseOps.phaseAt(Double.NaN)
        assertTrue(result.invalid)
        assertEquals(Phase.NIGHT, result.phase)
    }

    /** 正常：区间内色温原样返回，不钳制。 */
    @Test
    fun kelvinInRangeClean() {
        val result = PhaseOps.normalizeKelvin(5000)
        assertFalse(result.clamped)
        assertFalse(result.invalid)
        assertEquals(5000, result.kelvin)
    }

    /** 非法线：低于 2000K 钳到下限，同时标 clamped 与 invalid。 */
    @Test
    fun kelvinTooLowClampedInvalid() {
        val result = PhaseOps.normalizeKelvin(800)
        assertTrue(result.clamped)
        assertTrue(result.invalid)
        assertEquals(2000, result.kelvin)
    }

    /** 非法线：高于 10000K 钳到上限，同时标 clamped 与 invalid。 */
    @Test
    fun kelvinTooHighClampedInvalid() {
        val result = PhaseOps.normalizeKelvin(12000)
        assertTrue(result.clamped)
        assertTrue(result.invalid)
        assertEquals(10000, result.kelvin)
    }

    /** 正常：-6° 民用曙暮光端全暖，cool 为 0。 */
    @Test
    fun blendTwilightLowIsWarm() {
        val result = Blend.blend(-6.0)
        assertFalse(result.invalid)
        assertEquals(1.0, result.warm, 1e-9)
        assertEquals(0.0, result.cool, 1e-9)
    }

    /** 正常：+6° 端全冷，warm 为 0。 */
    @Test
    fun blendHighIsCool() {
        val result = Blend.blend(6.0)
        assertEquals(0.0, result.warm, 1e-9)
        assertEquals(1.0, result.cool, 1e-9)
    }

    /** 边界：高度角 0° 暖冷各半，权重和恒为 1。 */
    @Test
    fun blendZeroAngleBalanced() {
        val result = Blend.blend(0.0)
        assertEquals(0.5, result.warm, 1e-9)
        assertEquals(0.5, result.cool, 1e-9)
    }

    /** 非法线：高度角非有限值判 invalid，权重归 0。 */
    @Test
    fun blendNonFiniteInvalidZeroWeights() {
        val result = Blend.blend(Double.POSITIVE_INFINITY)
        assertTrue(result.invalid)
        assertEquals(0.0, result.warm, 1e-9)
        assertEquals(0.0, result.cool, 1e-9)
    }

    /** 边界：高度角越出 ±6° 钳回端点并标 clamped。 */
    @Test
    fun blendOutsideRangeClamped() {
        val low = Blend.blend(-20.0)
        assertTrue(low.clamped)
        assertEquals(1.0, low.warm, 1e-9)
        val high = Blend.blend(20.0)
        assertTrue(high.clamped)
        assertEquals(1.0, high.cool, 1e-9)
    }

    /** 对账：boundary/clamped/invalid 逐项进画像，平均色温与昼夜时长比可对账。 */
    @Test
    fun recorderBranchesMatchOperations() {
        val recorder = DayNightStatsRecorder()
        recorder.recordPhase(PhaseOps.phaseAt(7.0), 1.0) // boundary
        recorder.recordPhase(PhaseOps.phaseAt(12.0), 2.0) // day
        recorder.recordPhase(PhaseOps.phaseAt(2.0), 3.0) // night
        recorder.recordKelvin(PhaseOps.normalizeKelvin(500)) // clamped + invalid
        recorder.recordBlend(Blend.blend(30.0)) // clamped
        val stats = recorder.snapshot()
        assertEquals(3L, stats.sampleCalls)
        assertEquals(1L, stats.boundary)
        assertEquals(2L, stats.clamped)
        assertEquals(1L, stats.invalid)
        assertEquals(2.0 / 3.0, stats.dayNightRatio, 1e-9)
        assertTrue(stats.averageKelvin in 0.0..10000.0)
    }

    /** 边界：空快照各项归零、时长比 0 不除零。 */
    @Test
    fun emptyStatsZeroed() {
        assertEquals(0L, DayNightStats.Empty.sampleCalls)
        assertEquals(0.0, DayNightStats.Empty.averageKelvin, 1e-9)
        assertEquals(0.0, DayNightStats.Empty.dayNightRatio, 1e-9)
    }
}
