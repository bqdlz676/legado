package io.legado.app.core.a2.net2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * net2 三包件（RetryPolicy / ConcurrencyBudget / NetStatsRecorder）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：指数退避带上限与确定性抖动；超限标 exhausted 不死循环；
 * 次数 ≤0 判 invalid；超并发排队标 queued，排队超时标 timedOut；配额耗尽；快照对账。
 */
class Net2Test {

    /** 正常：限额内决策 RETRY，延迟落在基数与上限之间。 */
    @Test
    fun retryWithinLimitReturnsRetry() {
        val policy = RetryPolicy(maxAttempts = 3, baseDelayMillis = 100, maxDelayMillis = 1000, jitterFraction = 0.0)
        val decision = policy.decide(1)
        assertEquals(RetryOutcome.RETRY, decision.outcome)
        assertTrue(decision.delayMillis >= 100L)
        assertTrue(decision.delayMillis <= 1000L)
    }

    /** 边界：超过最大次数标 EXHAUSTED，延迟恒 0，调用方停止重试（不死循环）。 */
    @Test
    fun exhaustedAfterLimitHasZeroDelay() {
        val policy = RetryPolicy(maxAttempts = 3, baseDelayMillis = 100, maxDelayMillis = 1000, jitterFraction = 0.0)
        val decision = policy.decide(4)
        assertEquals(RetryOutcome.EXHAUSTED, decision.outcome)
        assertEquals(0L, decision.delayMillis)
    }

    /** 非法输入：最大次数 ≤0 策略非法，任何尝试都返 INVALID。 */
    @Test
    fun zeroMaxAttemptsIsInvalid() {
        val policy = RetryPolicy(maxAttempts = 0, baseDelayMillis = 100, maxDelayMillis = 1000, jitterFraction = 0.0)
        assertTrue(policy.invalid)
        assertEquals(RetryOutcome.INVALID, policy.decide(1).outcome)
    }

    /** 非法输入：基数延迟 ≤0 策略非法。 */
    @Test
    fun zeroBaseDelayIsInvalid() {
        val policy = RetryPolicy(maxAttempts = 3, baseDelayMillis = 0, maxDelayMillis = 1000, jitterFraction = 0.0)
        assertTrue(policy.invalid)
        assertEquals(RetryOutcome.INVALID, policy.decide(1).outcome)
    }

    /** 边界：退避被上限截断，不超过 maxDelayMillis。 */
    @Test
    fun backoffCappedAtMaxDelay() {
        val policy = RetryPolicy(maxAttempts = 5, baseDelayMillis = 100, maxDelayMillis = 150, jitterFraction = 0.0)
        val decision = policy.decide(5)
        assertEquals(RetryOutcome.RETRY, decision.outcome)
        assertTrue(decision.delayMillis <= 150L)
    }

    /** 正常：抖动关闭时延迟确定可回放；开启抖动后结果仍非负且不超过双倍上限。 */
    @Test
    fun jitterKeepsDelayBounded() {
        val quiet = RetryPolicy(3, 100, 1000, 0.0)
        assertEquals(quiet.decide(2).delayMillis, quiet.decide(2).delayMillis)
        // 抖动分量在 ±fraction 内，最坏翻倍；不出现负延迟。
        val shaky = RetryPolicy(3, 100, 1000, 1.0)
        val delay = shaky.decide(2).delayMillis
        assertTrue(delay >= 0L)
        assertTrue(delay <= 2000L)
    }

    /** 正常：并发槽未满放行；槽满后申请标 QUEUED。 */
    @Test
    fun underConcurrencyGrantedThenQueued() {
        val budget = ConcurrencyBudget(maxConcurrent = 2, quota = 10, timeoutMillis = 500)
        assertEquals(BudgetOutcome.GRANTED, budget.acquire(0).outcome)
        assertEquals(BudgetOutcome.GRANTED, budget.acquire(0).outcome)
        assertEquals(BudgetOutcome.QUEUED, budget.acquire(0).outcome)
        assertEquals(2, budget.activeCount())
    }

    /** 边界：排队等待超过 timeoutMillis 标 TIMED_OUT，并回带已等待时长。 */
    @Test
    fun queueBeyondTimeoutTimesOut() {
        val budget = ConcurrencyBudget(maxConcurrent = 1, quota = 10, timeoutMillis = 500)
        budget.acquire(0)
        assertEquals(BudgetOutcome.QUEUED, budget.acquire(0).outcome)
        val late = budget.acquire(600)
        assertEquals(BudgetOutcome.TIMED_OUT, late.outcome)
        assertTrue(late.waitMillis >= 500L)
    }

    /** 边界：累计放行达 quota 后标 QUOTA_EXHAUSTED。 */
    @Test
    fun exhaustedAfterQuota() {
        val budget = ConcurrencyBudget(maxConcurrent = 2, quota = 1, timeoutMillis = 500)
        assertEquals(BudgetOutcome.GRANTED, budget.acquire(0).outcome)
        assertEquals(BudgetOutcome.QUOTA_EXHAUSTED, budget.acquire(0).outcome)
        assertEquals(1, budget.grantedCount())
    }

    /** 非法输入：并发上限 ≤0 策略非法，不放行也不排队。 */
    @Test
    fun invalidBudgetRejectsEverything() {
        val budget = ConcurrencyBudget(maxConcurrent = 0, quota = 10, timeoutMillis = 500)
        assertTrue(budget.invalid)
        assertEquals(BudgetOutcome.INVALID, budget.acquire(0).outcome)
    }

    /** 正常：释放槽位后可再次放行，配额不回补。 */
    @Test
    fun releaseFreesActiveSlot() {
        val budget = ConcurrencyBudget(maxConcurrent = 1, quota = 10, timeoutMillis = 500)
        budget.acquire(0)
        budget.release()
        assertEquals(0, budget.activeCount())
        assertEquals(BudgetOutcome.GRANTED, budget.acquire(0).outcome)
        assertEquals(2, budget.grantedCount())
    }

    /** 非法输入：尝试次数 <1 判 INVALID，不进入退避计算。 */
    @Test
    fun attemptBelowOneIsInvalid() {
        val policy = RetryPolicy(3, 100, 1000, 0.0)
        assertEquals(RetryOutcome.INVALID, policy.decide(0).outcome)
    }

    /** 对账：五类计数与逐条记录一致；Empty 归零。 */
    @Test
    fun statsRecorderSnapshotMatches() {
        val recorder = NetStatsRecorder()
        recorder.recordRequest()
        recorder.recordRetry()
        recorder.recordExhausted()
        recorder.recordQueued()
        recorder.recordTimedOut()
        val stats = recorder.snapshot()
        assertEquals(1L, stats.requests)
        assertEquals(1L, stats.retries)
        assertEquals(1L, stats.exhausted)
        assertEquals(1L, stats.queued)
        assertEquals(1L, stats.timedOut)
        assertFalse(NetStats.Empty === stats)
        assertEquals(0L, NetStats.Empty.requests)
    }
}
