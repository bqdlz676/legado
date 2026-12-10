package io.legado.app.core.readpace.pace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 每千字耗时估计纯函数单测（只用 org.junit，禁 kotlin.test）。
 *
 * 覆盖：空 / 单样本回落默认、双样本成速、负字数 / 零时长 / 零字数排除、离群剔除留痕、
 * 剔离群后样本不足回落默认、汇总口径与离群条数。不读系统钟、不做除零运算。
 */
class PaceThousandTestLegacy {

    private fun sample(id: String, words: Long, durationMs: Long) =
        PaceThousandSample(sampleId = id, words = words, durationMs = durationMs)

    @Test
    fun `空样本判不足且回落默认耗时`() {
        val result = PaceThousandEstimator.estimate(emptyList())
        assertTrue(result.status is PaceThousandStatus.Insufficient)
        assertEquals(PaceThousandEstimator.DEFAULT_MS_PER_THOUSAND, result.msPerThousandWords)
        assertEquals(0, result.sampleCount)
        assertEquals(0, result.outlierCount)
        assertTrue(result.traces.any { it.reason == PaceThousandEstimator.REASON_DEFAULT_FALLBACK })
    }

    @Test
    fun `单样本判不足不给假速度`() {
        val result = PaceThousandEstimator.estimate(listOf(sample("s1", 600, 300_000)))
        assertTrue(result.status is PaceThousandStatus.Insufficient)
        assertEquals(PaceThousandEstimator.DEFAULT_MS_PER_THOUSAND, result.msPerThousandWords)
        assertEquals(1, result.sampleCount)
    }

    @Test
    fun `双正常样本足够时估算每千字耗时`() {
        val result = PaceThousandEstimator.estimate(
            listOf(sample("s1", 600, 300_000), sample("s2", 600, 300_000))
        )
        assertTrue(result.status is PaceThousandStatus.Enough)
        // 总时长 600000ms / 总字数 1200 → 每千字 500000ms
        assertEquals(500_000L, result.msPerThousandWords)
        assertEquals(1_200L, result.totalWords)
        assertEquals(600_000L, result.totalMs)
        assertEquals(2, result.sampleCount)
        assertEquals(0, result.outlierCount)
    }

    @Test
    fun `负字数样本排除并留痕`() {
        val result = PaceThousandEstimator.estimate(
            listOf(
                sample("bad", -10, 300_000),
                sample("s1", 600, 300_000),
                sample("s2", 600, 300_000),
            )
        )
        assertTrue(result.status is PaceThousandStatus.Enough)
        assertEquals(2, result.sampleCount)
        assertTrue(result.traces.any { it.reason == PaceThousandEstimator.REASON_INVALID_WORDS })
    }

    @Test
    fun `零时长样本排除并留痕`() {
        val result = PaceThousandEstimator.estimate(
            listOf(
                sample("bad", 600, 0),
                sample("s1", 600, 300_000),
                sample("s2", 600, 300_000),
            )
        )
        assertTrue(result.status is PaceThousandStatus.Enough)
        assertEquals(2, result.sampleCount)
        assertTrue(result.traces.any { it.reason == PaceThousandEstimator.REASON_INVALID_DURATION })
    }

    @Test
    fun `零字数样本按无效排除`() {
        val result = PaceThousandEstimator.estimate(
            listOf(
                sample("bad", 0, 300_000),
                sample("s1", 600, 300_000),
                sample("s2", 600, 300_000),
            )
        )
        assertTrue(result.status is PaceThousandStatus.Enough)
        assertEquals(2, result.sampleCount)
    }

    @Test
    fun `离群样本剔除并留痕且不进汇总`() {
        val result = PaceThousandEstimator.estimate(
            listOf(
                sample("s1", 600, 300_000),
                sample("s2", 600, 300_000),
                sample("out", 600, 3_000_000),
            )
        )
        assertTrue(result.status is PaceThousandStatus.Enough)
        assertEquals(1, result.outlierCount)
        assertEquals(2, result.sampleCount)
        assertEquals(1_200L, result.totalWords)
        assertEquals(600_000L, result.totalMs)
        assertTrue(result.traces.any { it.reason == PaceThousandEstimator.REASON_OUTLIER })
    }

    @Test
    fun `剔离群后样本不足回落默认值`() {
        // 中位成本 1000ms/千字：100 低于下沿、100000 高于上沿，均判离群，仅剩 1 条有效。
        val result = PaceThousandEstimator.estimate(
            listOf(
                sample("fast", 6_000, 600),
                sample("mid", 600, 600_000),
                sample("slow", 60, 6_000_000),
            )
        )
        assertTrue(result.status is PaceThousandStatus.Insufficient)
        assertEquals(PaceThousandEstimator.DEFAULT_MS_PER_THOUSAND, result.msPerThousandWords)
        assertEquals(1, result.sampleCount)
        assertEquals(2, result.outlierCount)
        assertTrue(result.traces.any { it.reason == PaceThousandEstimator.REASON_DEFAULT_FALLBACK })
    }

    @Test
    fun `默认兜底耗时为五分钟每千字`() {
        assertEquals(300_000L, PaceThousandEstimator.DEFAULT_MS_PER_THOUSAND)
    }

    @Test
    fun `离群带倍率常量落在合理区间`() {
        assertTrue(PaceThousandEstimator.LOW_RATIO in 0.0..1.0)
        assertTrue(PaceThousandEstimator.HIGH_RATIO > 1.0)
    }

    @Test
    fun `留痕按处理顺序可回源到样本标识`() {
        val result = PaceThousandEstimator.estimate(
            listOf(
                sample("bad", -1, 100),
                sample("out", 600, 3_000_000),
                sample("s1", 600, 300_000),
                sample("s2", 600, 300_000),
            )
        )
        assertTrue(result.traces.first().sampleId == "bad")
        assertTrue(result.traces.any { it.sampleId == "out" })
    }
}
