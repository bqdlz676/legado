package io.legado.app.core.compute

import io.legado.app.core.compute.DebounceState
import io.legado.app.core.compute.DebounceWindow
import io.legado.app.core.compute.ThrottleState
import io.legado.app.core.compute.ThrottleWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DebounceWindow] / [ThrottleWindow] 窗口聚合单测（纯 JVM，时刻全部参数注入）。
 *
 * 断言回源生产件 KDoc：去抖重置计时器 trailing 收口、节流首放压后、负值按 0 兜底、
 * 时钟回拨压住不发；每条标注改坏推演。
 */
class WindowAggregatesTest {

    @Test
    fun `去抖窗口内新事件重置计时器不满不发出`() {
        // 红点：accept 未重置时刻，evaluate 按首次事件计时提前放行，shouldEmit 断言会红。
        var state = DebounceWindow.accept(DebounceState.idle(), now = 0L, key = "a").state
        state = DebounceWindow.accept(state, now = 50L, key = "b").state
        val decision = DebounceWindow.evaluate(state, now = 100L, delayMs = 100L)
        assertFalse(decision.shouldEmit)
        assertEquals("b", decision.state.pendingKey)
    }

    @Test
    fun `去抖静默满窗口发出 trailing 并清空待发`() {
        // 红点：满窗仍压住、或发出后未清待发，shouldEmit / pendingKey 断言会红。
        var state = DebounceWindow.accept(DebounceState.idle(), now = 0L, key = "a").state
        val decision = DebounceWindow.evaluate(state, now = 100L, delayMs = 100L)
        assertTrue(decision.shouldEmit)
        assertNull(decision.state.pendingKey)
    }

    @Test
    fun `去抖边界一零窗口立即放行`() {
        // 红点：delay=0 未兜底、仍要求正间隔，evaluate 压住断言会红。
        val state = DebounceWindow.accept(DebounceState.idle(), now = 0L, key = "a").state
        val decision = DebounceWindow.evaluate(state, now = 0L, delayMs = 0L)
        assertTrue(decision.shouldEmit)
    }

    @Test
    fun `去抖边界二无待发事件原样保留状态`() {
        // 红点：空状态 evaluate 凭空造出待发键，pendingKey 断言会红。
        val decision = DebounceWindow.evaluate(DebounceState.idle(), now = 100L, delayMs = 100L)
        assertFalse(decision.shouldEmit)
        assertNull(decision.state.pendingKey)
    }

    @Test
    fun `节流首事件立即放行间隔内重复事件压住`() {
        // 红点：节流首事件被压、或间隔内重复放行，两处 shouldEmit 断言会红。
        val first = ThrottleWindow.accept(ThrottleState.idle(), now = 0L, key = "a", intervalMs = 100L)
        assertTrue(first.shouldEmit)
        val second = ThrottleWindow.accept(first.state, now = 50L, key = "b", intervalMs = 100L)
        assertFalse(second.shouldEmit)
        assertEquals(0L, second.state.lastEmittedAt)
    }

    @Test
    fun `节流满间隔后下一事件再次放行`() {
        // 红点：满间隔仍压住、或压住时回退上次时刻，放行断言会红。
        val first = ThrottleWindow.accept(ThrottleState.idle(), now = 0L, key = "a", intervalMs = 100L)
        val third = ThrottleWindow.accept(first.state, now = 100L, key = "c", intervalMs = 100L)
        assertTrue(third.shouldEmit)
        assertEquals(100L, third.state.lastEmittedAt)
    }

    @Test
    fun `节流边界一负间隔按零处理后续事件即放行`() {
        // 红点：负间隔未 clamp 导致时差比较方向异常，第二事件放行断言会红。
        val first = ThrottleWindow.accept(ThrottleState.idle(), now = 0L, key = "a", intervalMs = -10L)
        val second = ThrottleWindow.accept(first.state, now = 1L, key = "b", intervalMs = -10L)
        assertTrue(second.shouldEmit)
    }

    @Test
    fun `节流边界二时钟回拨时差为负压住不发`() {
        // 反例必失败用例：若实现用绝对值比较时差，回拨事件会被误放行，本用例红。
        val first = ThrottleWindow.accept(ThrottleState.idle(), now = 100L, key = "a", intervalMs = 100L)
        val skewed = ThrottleWindow.accept(first.state, now = 40L, key = "b", intervalMs = 100L)
        assertFalse(skewed.shouldEmit)
        assertEquals(100L, skewed.state.lastEmittedAt)
    }
}
