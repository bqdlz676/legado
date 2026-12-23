package io.legado.app.core.a2.health2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * health2 对照实现单测：覆盖正常 / 边界 / 非法三类输入，断言窗口判定与分级口径。
 */
class Health2Test {

    // 正常：内存占比按已用 / 总量计算。
    @Test
    fun memoryRatioNormal() {
        assertEquals(0.5, MemorySample(512, 1024).ratio(), 1e-9)
    }

    // 非法：总量非正返回 0，不除零。
    @Test
    fun memoryInvalidTotalReturnsZero() {
        assertEquals(0.0, MemorySample(100, 0).ratio(), 1e-9)
        assertFalse(HealthCheck.isValidMemory(MemorySample(100, -1)))
    }

    // 边界：占比钳制到 0..1，负值归零、超一截到 1。
    @Test
    fun clampRatioBounds() {
        assertEquals(0.0, HealthCheck.clampRatio(-0.2), 1e-9)
        assertEquals(1.0, HealthCheck.clampRatio(1.4), 1e-9)
        assertEquals(0.6, HealthCheck.clampRatio(0.6), 1e-9)
    }

    // 正常：慢帧条数按阈值统计。
    @Test
    fun slowFrameCountCountsOverThreshold() {
        assertEquals(2, HealthCheck.slowFrameCount(listOf(12.0, 20.0, 9.0, 30.0), 15.0))
    }

    // 正常：连续超阈值帧成窗判卡顿。
    @Test
    fun stuckWindowDetectsConsecutiveSlowFrames() {
        assertTrue(HealthCheck.isStuckWindow(listOf(20.0, 20.0, 20.0), 15.0, 3))
    }

    // 边界：孤立慢帧不成窗，不判卡顿。
    @Test
    fun isolatedSlowFrameNotStuck() {
        assertFalse(HealthCheck.isStuckWindow(listOf(20.0, 9.0, 9.0), 15.0, 3))
    }

    // 边界：空窗口与连续数非法不判卡顿。
    @Test
    fun emptyAndInvalidWindowNotStuck() {
        assertFalse(HealthCheck.isStuckWindow(emptyList(), 15.0, 3))
        assertFalse(HealthCheck.isStuckWindow(listOf(20.0, 20.0), 15.0, 0))
    }

    // 正常：低负载无慢帧判正常。
    @Test
    fun judgeHealthy() {
        val v = HealthVerdict.judge(0.2, stuck = false, slowFrames = 0, memoryValid = true)
        assertEquals(HealthLevel.HEALTHY, v.level)
        assertEquals(EntryTag.ASSUMED, v.tag)
    }

    // 正常：有慢帧但未卡顿判提示。
    @Test
    fun judgeNoticeOnSlowFrames() {
        val v = HealthVerdict.judge(0.3, stuck = false, slowFrames = 2, memoryValid = true)
        assertEquals(HealthLevel.NOTICE, v.level)
        assertTrue(v.reasons.any { it.contains("慢帧") })
    }

    // 正常：卡顿窗口判降级。
    @Test
    fun judgeDegradedOnStuck() {
        val v = HealthVerdict.judge(0.3, stuck = true, slowFrames = 1, memoryValid = true)
        assertEquals(HealthLevel.DEGRADED, v.level)
    }

    // 正常：内存占比达严重线判严重。
    @Test
    fun judgeCriticalOnMemoryPressure() {
        val v = HealthVerdict.judge(0.95, stuck = false, slowFrames = 0, memoryValid = true)
        assertEquals(HealthLevel.CRITICAL, v.level)
    }

    // 非法：内存样本非法时收口提示档，标记 INVALID。
    @Test
    fun judgeInvalidMemoryClosesToNotice() {
        val v = HealthVerdict.judge(0.95, stuck = false, slowFrames = 0, memoryValid = false)
        assertEquals(HealthLevel.NOTICE, v.level)
        assertEquals(EntryTag.INVALID, v.tag)
    }

    // 边界：超 1 占比被钳制，标记 CLAMPED。
    @Test
    fun judgeClampedRatioTagged() {
        val v = HealthVerdict.judge(1.4, stuck = false, slowFrames = 0, memoryValid = true)
        assertEquals(EntryTag.CLAMPED, v.tag)
    }

    // 正常：内存聚合均值 / 峰值只取合法样本，非法样本单列计数。
    @Test
    fun memoryAggregatesSkipInvalidSamples() {
        val samples = listOf(MemorySample(512, 1024), MemorySample(256, 1024), MemorySample(100, 0))
        assertEquals(0.375, HealthCheck.averageRatio(samples), 1e-9)
        assertEquals(0.5, HealthCheck.maxRatio(samples), 1e-9)
        assertEquals(1, HealthCheck.invalidSampleCount(samples))
    }

    // 正常：记录仪按分级入账，卡顿窗口与内存样本分别累计；空基线归零。
    @Test
    fun statsRecorderTracksLevels() {
        val recorder = HealthStatsRecorder()
        recorder.record(HealthVerdict.judge(0.2, false, 0, true), false, 0.2, true)
        recorder.record(HealthVerdict.judge(0.95, true, 4, true), true, 0.95, true)
        val snap = recorder.snapshot()
        assertEquals(2, snap.checks)
        assertEquals(1, snap.healthy)
        assertEquals(1, snap.critical)
        assertEquals(1, snap.stuckWindows)
        assertEquals(2, snap.memorySamples)
        assertTrue(snap.avgMemoryRatio > 0)
        assertEquals(HealthStatsSnapshot.EMPTY.checks, 0)
    }
}
