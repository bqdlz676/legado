package io.legado.app.core.a2.perf2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * perf2 三包件（FrameSampler / Verdict / PerfStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：预算内不掉帧、超预算计 dropped；连续达阈值标 degrade；
 * 样本 <10 分位返 null 不外推；窗口 ≤0、预算 ≤0 判 invalid；统计分母不除零。
 */
class Perf2Test {

    /** 正常：预算内帧不判掉帧，回执 dropped=false。 */
    @Test
    fun withinBudgetNotDropped() {
        val verdict = Verdict(budgetMs = 16L)
        val result = verdict.record(10L)
        assertEquals(false, result.dropped)
        assertEquals(false, result.degrade)
        assertEquals(0L, verdict.snapshot().dropped)
    }

    /** 正常：超预算帧计 dropped，计数 +1。 */
    @Test
    fun overBudgetCountsDropped() {
        val verdict = Verdict(budgetMs = 16L)
        val result = verdict.record(20L)
        assertTrue(result.dropped)
        assertEquals(1L, verdict.snapshot().dropped)
    }

    /** 边界：连续超预算达阈值标 degrade，回执带降级建议文案。 */
    @Test
    fun consecutiveOverBudgetTriggersDegrade() {
        val verdict = Verdict(budgetMs = 16L, degradeThreshold = 3)
        verdict.record(20L)
        verdict.record(20L)
        val third = verdict.record(20L)
        assertTrue(third.degrade)
        assertTrue(!third.suggestion.isNullOrEmpty())
        assertEquals(1L, verdict.snapshot().degrade)
    }

    /** 边界：回落到预算内后连续段清零，再超预算从头计数，不残留旧 streak。 */
    @Test
    fun recoveryResetsStreak() {
        val verdict = Verdict(budgetMs = 16L, degradeThreshold = 3)
        verdict.record(20L)
        verdict.record(20L)
        verdict.record(10L) // 回落清零
        verdict.record(20L)
        verdict.record(20L)
        assertEquals(0L, verdict.snapshot().degrade)
    }

    /** 边界：滑动窗口只留最近 N 帧，最老样本被踢出，均值按留存帧算。 */
    @Test
    fun slidingWindowDropsOldest() {
        val sampler = FrameSampler(window = 3)
        sampler.sample(1L)
        sampler.sample(2L)
        sampler.sample(3L)
        sampler.sample(4L)
        assertEquals(3, sampler.sampleCount())
        assertEquals(3.0, sampler.average()!!, 1e-9) // (2+3+4)/3
    }

    /** 正常：满 10 样本后三档分位按最近秩出值，不返 null。 */
    @Test
    fun percentilesAfterEnoughSamples() {
        val sampler = FrameSampler(window = 60)
        for (frame in 1..12) sampler.sample(frame.toLong())
        assertEquals(6.0, sampler.p50()!!, 1e-9)
        assertEquals(11.0, sampler.p90()!!, 1e-9)
        assertEquals(12.0, sampler.p99()!!, 1e-9)
    }

    /** 边界：样本 <10 标 sparse，分位返 null，不外推。 */
    @Test
    fun sparseSamplesYieldNullPercentiles() {
        val sampler = FrameSampler(window = 60)
        for (frame in 1..5) sampler.sample(frame.toLong())
        assertTrue(sampler.isSparse())
        assertEquals(5L, sampler.sparseCount())
        assertNull(sampler.p50())
        assertNull(sampler.p90())
        assertNull(sampler.p99())
    }

    /** 非法：预算 ≤0 判 invalid，record 不判掉帧、不进降级支路。 */
    @Test
    fun invalidBudgetNeverDrops() {
        val verdict = Verdict(budgetMs = 0L)
        assertTrue(verdict.invalid)
        val result = verdict.record(999L)
        assertEquals(false, result.dropped)
        assertEquals(0L, verdict.snapshot().dropped)
    }

    /** 非法：采样窗口 ≤0 判 invalid，不出分位、不留样本。 */
    @Test
    fun invalidWindowKeepsNoSamples() {
        val sampler = FrameSampler(window = 0)
        assertTrue(sampler.invalid)
        sampler.sample(5L)
        assertEquals(0, sampler.sampleCount())
        assertNull(sampler.p50())
    }

    /** 统计：空窗口均值按 0.0 出快照，不拿 null 拆字段。 */
    @Test
    fun emptySnapshotAvgIsZero() {
        val verdict = Verdict(budgetMs = 16L)
        assertEquals(0.0, verdict.snapshot().avgMs, 1e-9)
    }

    /** 边界：degrade 只在首次触阈值记一次 episode，连续加重不重复计数。 */
    @Test
    fun degradeCountedOncePerEpisode() {
        val verdict = Verdict(budgetMs = 16L, degradeThreshold = 3)
        repeat(5) { verdict.record(20L) }
        assertEquals(1L, verdict.snapshot().degrade)
    }

    /** 边界：回落之后再次连续超预算，第二次触阈值另记一次 degrade。 */
    @Test
    fun secondEpisodeCountsAgain() {
        val verdict = Verdict(budgetMs = 16L, degradeThreshold = 3)
        repeat(3) { verdict.record(20L) }
        verdict.record(10L)
        repeat(3) { verdict.record(20L) }
        assertEquals(2L, verdict.snapshot().degrade)
    }

    /** 统计：无帧时掉帧占比记 0，不除零。 */
    @Test
    fun droppedRatioNoDivideByZero() {
        assertEquals(0.0, PerfStats.Empty.droppedRatio, 1e-9)
    }
}
