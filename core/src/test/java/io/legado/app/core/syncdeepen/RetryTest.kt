package io.legado.app.core.syncdeepen

import io.legado.app.core.syncdeepen.retry.RetryPolicy
import io.legado.app.core.syncdeepen.retry.RetryReason
import io.legado.app.core.syncdeepen.retry.RetryScheduler
import io.legado.app.core.syncdeepen.retry.RetryState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * syncdeepen/retry 单测（纯 JVM，只用 org.junit）。
 * 覆盖：首试基准退避、逐次指数增长、超上限封顶、最大次数耗尽、连败长冷却、
 * 成功清零、失败累加、策略非法拒绝、默认策略基线、耗尽留痕、裁决时刻入参、封顶留痕。
 */
class RetryTest {

    private fun policy(
        maxAttempts: Int = 5,
        baseDelayMs: Long = 1_000,
        maxDelayMs: Long = 30_000,
        factor: Double = 2.0,
        cooldownMs: Long = 300_000,
        threshold: Int = 3,
    ) = RetryPolicy(maxAttempts, baseDelayMs, maxDelayMs, factor, cooldownMs, threshold)

    @Test
    fun `首次重试按基准退避且不封顶`() {
        val decision = RetryScheduler.nextDecision(RetryState.fresh(), policy(), nowMs = 100)
        assertTrue(decision.proceed)
        assertEquals(1_000, decision.backoffMs)
        assertEquals(RetryReason.Exponential, decision.reason)
    }

    @Test
    fun `第二次重试按底数翻倍`() {
        val state = RetryState(attempt = 1, consecutiveFailures = 1, lastBackoffMs = 1_000, cooledDown = false)
        val decision = RetryScheduler.nextDecision(state, policy(), nowMs = 200)
        assertEquals(2_000, decision.backoffMs)
        assertEquals(RetryReason.Exponential, decision.reason)
    }

    @Test
    fun `指数值超过单次上限封顶`() {
        val state = RetryState(attempt = 5, consecutiveFailures = 1, lastBackoffMs = 0, cooledDown = false)
        val p = policy(maxAttempts = 100, maxDelayMs = 5_000)
        val decision = RetryScheduler.nextDecision(state, p, nowMs = 300)
        assertEquals(5_000, decision.backoffMs)
        assertEquals(RetryReason.Capped, decision.reason)
        assertTrue(decision.traces.first().note.contains("封顶"))
    }

    @Test
    fun `达到最大尝试次数判耗尽不退避`() {
        val state = RetryState(attempt = 5, consecutiveFailures = 2, lastBackoffMs = 0, cooledDown = false)
        val decision = RetryScheduler.nextDecision(state, policy(maxAttempts = 5), nowMs = 400)
        assertFalse(decision.proceed)
        assertEquals(0, decision.backoffMs)
        assertEquals(RetryReason.Exhausted, decision.reason)
    }

    @Test
    fun `连败达阈值进入长冷却`() {
        val state = RetryState(attempt = 2, consecutiveFailures = 3, lastBackoffMs = 0, cooledDown = false)
        val decision = RetryScheduler.nextDecision(state, policy(), nowMs = 500)
        assertTrue(decision.proceed)
        assertEquals(300_000, decision.backoffMs)
        assertEquals(RetryReason.LongCooldown, decision.reason)
    }

    @Test
    fun `成功后失败计数全部清零`() {
        val reset = RetryScheduler.recordSuccess()
        assertEquals(0, reset.attempt)
        assertEquals(0, reset.consecutiveFailures)
        assertEquals(0, reset.lastBackoffMs)
        assertFalse(reset.cooledDown)
    }

    @Test
    fun `记录失败累计尝试与连败`() {
        val next = RetryScheduler.recordFailure(RetryState.fresh())
        assertEquals(1, next.attempt)
        assertEquals(1, next.consecutiveFailures)
    }

    @Test
    fun `策略非法参数构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) { policy(maxAttempts = 0) }
        assertThrows(IllegalArgumentException::class.java) { policy(factor = 0.5) }
        assertThrows(IllegalArgumentException::class.java) { policy(baseDelayMs = 10_000, maxDelayMs = 1_000) }
    }

    @Test
    fun `默认策略基线字段`() {
        val p = RetryPolicy.default()
        assertEquals(1_000, p.baseDelayMs)
        assertEquals(30_000, p.maxDelayMs)
        assertEquals(5, p.maxAttempts)
    }

    @Test
    fun `耗尽决策留痕原因与序号`() {
        val state = RetryState(attempt = 5, consecutiveFailures = 2, lastBackoffMs = 0, cooledDown = false)
        val decision = RetryScheduler.nextDecision(state, policy(maxAttempts = 5), nowMs = 600)
        assertEquals(RetryReason.Exhausted, decision.traces.first().reason)
        assertEquals(5, decision.traces.first().attempt)
    }

    @Test
    fun `裁决时刻由入参落留痕`() {
        val decision = RetryScheduler.nextDecision(RetryState.fresh(), policy(), nowMs = 777)
        assertEquals(777, decision.traces.first().decidedAtMs)
    }

    @Test
    fun `长冷却决策保留输入状态不改写`() {
        val state = RetryState(attempt = 2, consecutiveFailures = 3, lastBackoffMs = 0, cooledDown = false)
        val decision = RetryScheduler.nextDecision(state, policy(), nowMs = 800)
        assertEquals(2, decision.state.attempt)
        assertEquals(3, decision.state.consecutiveFailures)
    }
}
