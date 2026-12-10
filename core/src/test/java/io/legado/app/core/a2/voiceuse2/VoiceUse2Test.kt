package io.legado.app.core.a2.voiceuse2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * voiceuse2 三包件（Pitch / Pause / VoiceUseStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：音高 0.5–2.0、语速 0.5–3.0 越界钳制标 clamped；
 * 非有限值走 invalid；停顿按标点分档、负停顿收口到 0；统计快照与操作逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class VoiceUse2Test {

    /** 正常：音高语速都在区间内，原样保留，不标 clamped。 */
    @Test
    fun inRangeKept() {
        val p = Pitch.map(1.0, 1.0)
        assertFalse(p.invalid)
        assertFalse(p.clamped)
        assertEquals(1.0, p.pitch, 1e-9)
        assertEquals(1.0, p.rate, 1e-9)
    }

    /** 边界：音高超上限，钳到 2.0，标 clamped。 */
    @Test
    fun pitchAboveMaxClamped() {
        val p = Pitch.map(2.5, 1.0)
        assertTrue(p.clamped)
        assertFalse(p.invalid)
        assertEquals(2.0, p.pitch, 1e-9)
    }

    /** 边界：音高低于下限，钳到 0.5，标 clamped。 */
    @Test
    fun pitchBelowMinClamped() {
        val p = Pitch.map(0.2, 1.0)
        assertTrue(p.clamped)
        assertEquals(0.5, p.pitch, 1e-9)
    }

    /** 边界：语速超上限，钳到 3.0，标 clamped。 */
    @Test
    fun rateAboveMaxClamped() {
        val p = Pitch.map(1.0, 4.0)
        assertTrue(p.clamped)
        assertEquals(3.0, p.rate, 1e-9)
    }

    /** 边界：语速低于下限，钳到 0.5，标 clamped。 */
    @Test
    fun rateBelowMinClamped() {
        val p = Pitch.map(1.0, 0.2)
        assertTrue(p.clamped)
        assertEquals(0.5, p.rate, 1e-9)
    }

    /** 非法输入：NaN 音高判 invalid，回退中性 1.0，不进钳制支路。 */
    @Test
    fun nonFiniteInvalid() {
        val p = Pitch.map(Double.NaN, 1.0)
        assertTrue(p.invalid)
        assertFalse(p.clamped)
        assertEquals(1.0, p.pitch, 1e-9)
        assertEquals(1.0, p.rate, 1e-9)
    }

    /** 正常：句末标点停顿最长。 */
    @Test
    fun periodPauseLongest() {
        val r = Pause.after('。', 10, 100L)
        assertEquals(MarkKind.PERIOD, r.kind)
        assertEquals(110L, r.ms)
        assertFalse(r.clamped)
    }

    /** 正常：逗顿停顿居中，短于句末。 */
    @Test
    fun commaPauseMedium() {
        val r = Pause.after('，', 10, 100L)
        assertEquals(MarkKind.COMMA, r.kind)
        assertEquals(60L, r.ms)
    }

    /** 正常：冒号停顿短于逗顿。 */
    @Test
    fun colonPauseShorter() {
        val r = Pause.after('：', 10, 100L)
        assertEquals(MarkKind.COLON, r.kind)
        assertEquals(40L, r.ms)
    }

    /** 正常：非标点只给最轻的气口停顿。 */
    @Test
    fun otherMarkMinimal() {
        val r = Pause.after('a', 10, 100L)
        assertEquals(MarkKind.NONE, r.kind)
        assertEquals(25L, r.ms)
    }

    /** 非法输入：负基准停顿收口到 0，标 clamped。 */
    @Test
    fun negativeBaseClampedZero() {
        val r = Pause.after('，', 0, -10L)
        assertTrue(r.clamped)
        assertEquals(0L, r.ms)
    }

    /** 对账：合成混合干净/钳制/非法三条支路，计数与样本分母逐项一致。 */
    @Test
    fun recorderParamsCountersMatch() {
        val recorder = VoiceUseStatsRecorder()
        recorder.recordParams(Pitch.map(1.0, 1.0))
        recorder.recordParams(Pitch.map(1.0, 4.0))
        recorder.recordParams(Pitch.map(Double.NaN, 1.0))
        val stats = recorder.snapshot()
        assertEquals(3L, stats.synthesisCount)
        assertEquals(1L, stats.clamped)
        assertEquals(1L, stats.invalid)
        assertEquals(2L, stats.rateSamples)
    }

    /** 对账：平均语速只摊有效样本，非法样本不进分母。 */
    @Test
    fun averageRateValidOnly() {
        val recorder = VoiceUseStatsRecorder()
        recorder.recordParams(Pitch.map(1.0, 1.0))
        recorder.recordParams(Pitch.map(1.0, 3.0))
        recorder.recordParams(Pitch.map(Double.NaN, 2.0))
        val stats = recorder.snapshot()
        assertEquals((1.0 + 3.0) / 2.0, stats.averageRate, 1e-9)
    }

    /** 对账：停顿负收口计入 clamped，不占语速样本。 */
    @Test
    fun pauseClampedCounted() {
        val recorder = VoiceUseStatsRecorder()
        recorder.recordPause(Pause.after('，', 0, -10L))
        val stats = recorder.snapshot()
        assertEquals(1L, stats.clamped)
        assertEquals(0L, stats.rateSamples)
    }

    /** 边界：Empty 快照各项归零，平均语速 0，不除零。 */
    @Test
    fun emptyStatsZeroed() {
        assertEquals(0L, VoiceUseStats.Empty.synthesisCount)
        assertEquals(0L, VoiceUseStats.Empty.clamped)
        assertEquals(0L, VoiceUseStats.Empty.invalid)
        assertEquals(0L, VoiceUseStats.Empty.rateSamples)
        assertEquals(0.0, VoiceUseStats.Empty.averageRate, 1e-9)
    }
}
