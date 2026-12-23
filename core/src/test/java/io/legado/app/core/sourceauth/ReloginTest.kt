package io.legado.app.core.sourceauth

import io.legado.app.core.sourceauth.relogin.ReloginBackoffRule
import io.legado.app.core.sourceauth.relogin.ReloginLevel
import io.legado.app.core.sourceauth.relogin.ReloginState
import io.legado.app.core.sourceauth.relogin.ReloginTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sourceauth/relogin 单测（纯 JVM，只用 org.junit，不引 Android / androidx / 协程 / IO）。
 * 覆盖：指数退避序列、封顶、连败升级、耗尽停止、成功清零、计数与时刻回传、入参不被改写。
 */
class ReloginTest {

    private val nowMs = 1700000000000L
    private val rule = ReloginBackoffRule.default()

    private fun fail(state: ReloginState = ReloginState.fresh(), r: ReloginBackoffRule = rule) =
        ReloginTracker.recordFailure(state, r, nowMs)

    @Test
    fun `首次失败走普通档基准退避`() {
        val decision = fail()
        assertEquals(ReloginLevel.NORMAL, decision.level)
        assertTrue(decision.proceed)
        assertEquals(1, decision.state.consecutiveFailures)
        assertEquals(1, decision.state.totalFailures)
        assertEquals(rule.baseDelayMs, decision.backoffMs)
    }

    @Test
    fun `第二次失败按指数增长`() {
        val first = fail()
        val second = fail(first.state)
        assertEquals(ReloginLevel.NORMAL, second.level)
        assertEquals(2, second.state.consecutiveFailures)
        assertEquals(rule.baseDelayMs * rule.backoffFactor.toLong(), second.backoffMs)
    }

    @Test
    fun `指数超过封顶即截断`() {
        val tight = ReloginBackoffRule(
            baseDelayMs = 1_000L,
            backoffFactor = 2.0,
            maxDelayMs = 1_500L,
            escalateThreshold = 5,
            escalatedDelayMs = 60_000L,
            maxFailures = 6,
        )
        val first = fail(ReloginState.fresh(), tight)
        val second = fail(first.state, tight)
        assertEquals(1_500L, second.backoffMs)
        assertEquals(tight.maxDelayMs, second.state.lastBackoffMs)
    }

    @Test
    fun `连败达阈值升级长冷却`() {
        val first = fail()
        val second = fail(first.state)
        val third = fail(second.state)
        assertEquals(ReloginLevel.ESCALATED, third.level)
        assertTrue(third.proceed)
        assertEquals(rule.escalatedDelayMs, third.backoffMs)
        assertEquals(3, third.state.consecutiveFailures)
    }

    @Test
    fun `升级档仍累计总败`() {
        val first = fail()
        val second = fail(first.state)
        val third = fail(second.state)
        assertEquals(3, third.state.totalFailures)
        assertEquals(rule.escalatedDelayMs, third.state.lastBackoffMs)
    }

    @Test
    fun `连败达上限判耗尽停止重试`() {
        var state = ReloginState.fresh()
        var decision = fail(state)
        repeat(rule.maxFailures - 1) {
            state = decision.state
            decision = fail(state)
        }
        assertEquals(ReloginLevel.EXHAUSTED, decision.level)
        assertFalse(decision.proceed)
        assertEquals(0L, decision.backoffMs)
        assertEquals(rule.maxFailures, decision.state.consecutiveFailures)
    }

    @Test
    fun `成功后失败计数全部清零`() {
        val first = fail()
        val reset = ReloginTracker.recordSuccess()
        assertEquals(0, reset.consecutiveFailures)
        assertEquals(0, reset.totalFailures)
        assertEquals(0L, reset.lastBackoffMs)
        assertEquals(1, first.state.consecutiveFailures)
    }

    @Test
    fun `裁决时刻原样回传`() {
        val decision = ReloginTracker.recordFailure(ReloginState.fresh(), rule, 1700000000123L)
        assertEquals(1700000000123L, decision.decidedAtMs)
        assertEquals(1700000000123L, decision.trace.decidedAtMs)
    }

    @Test
    fun `留痕连败数与决策状态一致`() {
        val first = fail()
        val second = fail(first.state)
        assertEquals(second.state.consecutiveFailures, second.trace.consecutiveFailures)
        assertEquals(second.level, second.trace.level)
    }

    @Test
    fun `自定义阈值第二次即升级`() {
        val early = ReloginBackoffRule(
            baseDelayMs = 1_000L,
            backoffFactor = 2.0,
            maxDelayMs = 30_000L,
            escalateThreshold = 2,
            escalatedDelayMs = 120_000L,
            maxFailures = 5,
        )
        val first = fail(ReloginState.fresh(), early)
        val second = fail(first.state, early)
        assertEquals(ReloginLevel.ESCALATED, second.level)
        assertEquals(120_000L, second.backoffMs)
    }

    @Test
    fun `入参状态不被原地改写`() {
        val before = ReloginState.fresh()
        fail(before)
        assertEquals(0, before.consecutiveFailures)
        assertEquals(0, before.totalFailures)
    }

    @Test
    fun `耗尽后再记失败仍保持耗尽`() {
        var state = ReloginState.fresh()
        var decision = fail(state)
        repeat(rule.maxFailures - 1) {
            state = decision.state
            decision = fail(state)
        }
        val after = fail(decision.state)
        assertEquals(ReloginLevel.EXHAUSTED, after.level)
        assertFalse(after.proceed)
    }
}
