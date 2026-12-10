package io.legado.app.core.readingtime.pace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 效率估算纯函数单测（只用 org.junit，禁 kotlin.test）。
 *
 * 覆盖：空样本与单样本判不足、双样本速率估算、零字数返 0、零时长 / 负字数 / 负时长样本
 * 排除、汇总量与样本数口径、排除无效后有效样本仍可成速。不读系统钟、不做除零运算。
 */
class PaceTestLegacy {

    private fun sample(id: String, words: Long, durationMs: Long) =
        PaceSample(sampleId = id, words = words, durationMs = durationMs)

    @Test
    fun `空样本判不足且速率为 0`() {
        val result = PaceEstimator.estimate(emptyList())
        assertTrue(result.status is PaceStatus.Insufficient)
        assertEquals(0.0, result.wordsPerMinute, 0.0)
        assertEquals(0, result.sampleCount)
    }

    @Test
    fun `单样本判不足不给假速度`() {
        val result = PaceEstimator.estimate(listOf(sample("s1", 600, 300_000)))
        assertTrue(result.status is PaceStatus.Insufficient)
        assertEquals(0.0, result.wordsPerMinute, 0.0)
    }

    @Test
    fun `双样本足够时估算字数每分钟`() {
        val result = PaceEstimator.estimate(
            listOf(sample("s1", 600, 300_000), sample("s2", 600, 300_000))
        )
        assertTrue(result.status is PaceStatus.Enough)
        assertEquals(120.0, result.wordsPerMinute, 1e-9)
        assertEquals(1200L, result.totalWords)
        assertEquals(600_000L, result.totalMs)
        assertEquals(2, result.sampleCount)
    }

    @Test
    fun `字数为 0 时速率返 0 不除零`() {
        val result = PaceEstimator.estimate(
            listOf(sample("s1", 0, 300_000), sample("s2", 0, 300_000))
        )
        assertTrue(result.status is PaceStatus.Enough)
        assertEquals(0.0, result.wordsPerMinute, 0.0)
    }

    @Test
    fun `零时长样本排除后样本不足`() {
        val result = PaceEstimator.estimate(
            listOf(sample("s1", 600, 0), sample("s2", 600, 300_000))
        )
        assertTrue(result.status is PaceStatus.Insufficient)
        assertEquals(1, result.sampleCount)
    }

    @Test
    fun `负字数样本按缺字数排除`() {
        val result = PaceEstimator.estimate(
            listOf(sample("s1", -10, 300_000), sample("s2", 600, 300_000))
        )
        assertEquals(1, result.sampleCount)
        assertTrue(result.status is PaceStatus.Insufficient)
    }

    @Test
    fun `负时长样本排除`() {
        val result = PaceEstimator.estimate(
            listOf(sample("s1", 600, -5_000), sample("s2", 600, 300_000))
        )
        assertEquals(1, result.sampleCount)
        assertEquals(300_000L, result.totalMs)
    }

    @Test
    fun `排除无效样本后有效两条仍可成速`() {
        val result = PaceEstimator.estimate(
            listOf(
                sample("bad1", -1, 0),
                sample("bad2", 100, -1),
                sample("s1", 300, 300_000),
                sample("s2", 300, 300_000),
            )
        )
        assertTrue(result.status is PaceStatus.Enough)
        assertEquals(2, result.sampleCount)
        assertEquals(600L, result.totalWords)
        assertEquals(60.0, result.wordsPerMinute, 1e-9)
    }

    @Test
    fun `速率按汇总字数与汇总时长折算`() {
        val result = PaceEstimator.estimate(
            listOf(sample("s1", 900, 300_000), sample("s2", 300, 300_000))
        )
        assertTrue(result.status is PaceStatus.Enough)
        assertEquals(1200L, result.totalWords)
        assertEquals(120.0, result.wordsPerMinute, 1e-9)
    }
}
