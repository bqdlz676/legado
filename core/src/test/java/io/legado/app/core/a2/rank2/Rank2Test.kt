package io.legado.app.core.a2.rank2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 检索打分 / 加权融合 / 统计对账单测：锁定 BM25 式饱和、参数钳制留标、空文档兜底、
 * 权重归一与均分兜底、触上限截断、统计快照与空集归零。纯 JVM，仅 junit 与同包类型。
 */
class Rank2Test {

    @Test
    fun `higher frequency scores higher under saturation`() {
        // 断言①：同文档同参数下，词频 5 的得分高于词频 1，饱和但次序不反转。
        val low = RankScorer.score(freq = 1, docLen = 100, avgDocLen = 100, k1 = 1.5, b = 0.75, fieldWeight = 1.0)
        val high = RankScorer.score(freq = 5, docLen = 100, avgDocLen = 100, k1 = 1.5, b = 0.75, fieldWeight = 1.0)
        assertTrue(high.score > low.score)
        assertFalse(low.clamped || low.degenerate)
    }

    @Test
    fun `field weight multiplies the saturated score`() {
        // 断言②：字段权重按比例放大得分，权重 2 倍对应得分 2 倍。
        val one = RankScorer.score(freq = 3, docLen = 100, avgDocLen = 100, k1 = 1.5, b = 0.75, fieldWeight = 1.0)
        val two = RankScorer.score(freq = 3, docLen = 100, avgDocLen = 100, k1 = 1.5, b = 0.75, fieldWeight = 2.0)
        assertEquals(two.score, one.score * 2.0, 1e-9)
    }

    @Test
    fun `k1 out of range is clamped and flagged`() {
        // 断言③：k1 高于上边界被钳到 K1_MAX 并标 clamped；低于下边界同理。
        val tooHigh = RankScorer.score(freq = 2, docLen = 80, avgDocLen = 100, k1 = 9.0, b = 0.5, fieldWeight = 1.0)
        val tooLow = RankScorer.score(freq = 2, docLen = 80, avgDocLen = 100, k1 = -1.0, b = 0.5, fieldWeight = 1.0)
        assertTrue(tooHigh.clamped)
        assertTrue(tooLow.clamped)
    }

    @Test
    fun `b out of range is clamped and flagged`() {
        // 断言④：b 越界钳到 [0,1] 并标 clamped，合法区间内不标。
        val above = RankScorer.score(freq = 2, docLen = 80, avgDocLen = 100, k1 = 1.5, b = 1.6, fieldWeight = 1.0)
        val below = RankScorer.score(freq = 2, docLen = 80, avgDocLen = 100, k1 = 1.5, b = -0.4, fieldWeight = 1.0)
        val ok = RankScorer.score(freq = 2, docLen = 80, avgDocLen = 100, k1 = 1.5, b = 0.75, fieldWeight = 1.0)
        assertTrue(above.clamped)
        assertTrue(below.clamped)
        assertFalse(ok.clamped)
    }

    @Test
    fun `zero document length is degenerate and scores zero`() {
        // 断言⑤：文档长度为 0 判 degenerate，得分恒为 0，不做饱和运算。
        val result = RankScorer.score(freq = 4, docLen = 0, avgDocLen = 100, k1 = 1.5, b = 0.75, fieldWeight = 1.0)
        assertTrue(result.degenerate)
        assertEquals(0.0, result.score, 1e-9)
    }

    @Test
    fun `zero average length falls back to ratio one without crash`() {
        // 断言⑥：平均文档长度 ≤0 时长度比退回 1，正常出分，不除零、不标 degenerate。
        val result = RankScorer.score(freq = 2, docLen = 80, avgDocLen = 0, k1 = 1.5, b = 0.75, fieldWeight = 1.0)
        assertFalse(result.degenerate)
        assertTrue(result.score >= 0.0)
    }

    @Test
    fun `boost fuses weighted channels`() {
        // 断言⑦：权重 1:3 归一后加权求和，融合分 = 0.25×1 + 0.75×2 = 1.75。
        val result = RankBoost.boost(
            channels = listOf(BoostChannel(score = 1.0, weight = 1.0), BoostChannel(score = 2.0, weight = 3.0)),
            upperBound = 100.0,
        )
        assertEquals(1.75, result.score, 1e-9)
        assertFalse(result.invalid)
        assertFalse(result.capped)
        assertEquals(2, result.channelCount)
    }

    @Test
    fun `boost weights are normalized to sum one`() {
        // 断言⑧：权重 2:4 与 1:2 同口径，融合分一致，证明权重先归一再加权。
        val a = RankBoost.boost(listOf(BoostChannel(1.0, 2.0), BoostChannel(3.0, 4.0)), 100.0)
        val b = RankBoost.boost(listOf(BoostChannel(1.0, 1.0), BoostChannel(3.0, 2.0)), 100.0)
        assertEquals(b.score, a.score, 1e-9)
    }

    @Test
    fun `zero weight sum falls back to equal weights and invalid`() {
        // 断言⑨：权重全 0 判 invalid，退回各路均分兜底，融合分 = (2+4)/2 = 3。
        val result = RankBoost.boost(
            channels = listOf(BoostChannel(2.0, 0.0), BoostChannel(4.0, 0.0)),
            upperBound = 100.0,
        )
        assertTrue(result.invalid)
        assertEquals(3.0, result.score, 1e-9)
    }

    @Test
    fun `boost above upper bound is capped`() {
        // 断言⑩：融合分超过上限被截到上限并标 capped；未超不标。
        val capped = RankBoost.boost(listOf(BoostChannel(9.0, 1.0)), upperBound = 5.0)
        val loose = RankBoost.boost(listOf(BoostChannel(3.0, 1.0)), upperBound = 5.0)
        assertTrue(capped.capped)
        assertEquals(5.0, capped.score, 1e-9)
        assertFalse(loose.capped)
    }

    @Test
    fun `empty channels is invalid with zero score`() {
        // 断言⑪：空信号表判 invalid 返 0 分，不做除法。
        val result = RankBoost.boost(emptyList(), upperBound = 5.0)
        assertTrue(result.invalid)
        assertEquals(0.0, result.score, 1e-9)
        assertEquals(0, result.channelCount)
    }

    @Test
    fun `recorder reconciles counts average and best doc`() {
        // 断言⑫：一轮正常、一轮空文档、一轮触上限，四类计数、平均分与最高分文档对账。
        val recorder = RankStatsRecorder()
        recorder.record("a", 0.5, clamped = false, degenerate = false, capped = false, invalid = false)
        recorder.record("b", 0.0, clamped = false, degenerate = true, capped = false, invalid = false)
        recorder.record("c", 1.2, clamped = false, degenerate = false, capped = true, invalid = false)
        val stats = recorder.snapshot()
        assertEquals(3, stats.scoredCount)
        assertEquals(1, stats.degenerateCount)
        assertEquals(1, stats.cappedCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(0, stats.invalidCount)
        // 依 KDoc（avgScore=得分总和/打分次数）：0.5+0.0+1.2=1.7，degenerate 仍计入分母。
        assertEquals(1.7 / 3.0, stats.avgScore, 1e-9)
        assertEquals("c", stats.bestDocId)
        assertEquals(1.2, stats.bestScore, 1e-9)
    }

    @Test
    fun `empty recorder snapshot is zero without division`() {
        // 断言⑬：空累加器快照全归零；无打分时均分 0、最高分文档 null，不走除法。
        val stats = RankStatsRecorder().snapshot()
        assertEquals(RankStats.Empty, stats)
        assertEquals(0, stats.scoredCount)
        assertEquals(0.0, stats.avgScore, 1e-9)
        assertNull(stats.bestDocId)
    }

    @Test
    fun `negative frequency and score coerced to zero`() {
        // 断言⑭：负词频按 0 计；融合路负得分按 0 计，融合分不被拉成负数。
        val scored = RankScorer.score(freq = -3, docLen = 80, avgDocLen = 100, k1 = 1.5, b = 0.75, fieldWeight = 1.0)
        assertEquals(0.0, scored.score, 1e-9)
        val fused = RankBoost.boost(listOf(BoostChannel(score = -4.0, weight = 1.0)), upperBound = 10.0)
        assertEquals(0.0, fused.score, 1e-9)
    }

    @Test
    fun `best doc tie keeps the first recorded`() {
        // 断言⑮：同分平手保留最先记录者，快照次序可复现。
        val recorder = RankStatsRecorder()
        recorder.record("first", 1.0, false, false, false, false)
        recorder.record("second", 1.0, false, false, false, false)
        assertEquals("first", recorder.snapshot().bestDocId)
    }
}
