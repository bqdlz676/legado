package io.legado.app.core.lock.gesture

import io.legado.app.core.lock.gesture.throttle.CooldownClock
import io.legado.app.core.lock.gesture.throttle.CooldownPolicy
import io.legado.app.core.lock.gesture.throttle.CooldownSnapshot
import io.legado.app.core.lock.gesture.throttle.FailureCounter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CooldownSnapshot] 失败计数与冷却退避单测（纯 JVM，nowMs 全部注入，不读系统钟）。
 *
 * 断言回源生产件规则：零失败初始态、未达阈值不进冷却、达阈值开冷却窗、成功清零并
 * 作废冷却、指数退避翻倍、窗口封顶、负 / 极大计数钳制、时间窗边界（等号归已出窗）、
 * 确定性、未达阈值不开窗。
 */
class ThrottleTest {

    private fun fail(snapshot: CooldownSnapshot, nowMs: Long = 1_000L): CooldownSnapshot =
        CooldownSnapshot.applyFailure(snapshot, nowMs)

    @Test
    fun `初始快照：零失败、无在途冷却、剩余 0`() {
        val s = CooldownSnapshot.idle()
        assertEquals(0, s.counter.count)
        assertFalse(s.inCooldown(0L))
        assertEquals(0L, s.remaining(0L))
    }

    @Test
    fun `失败 1 次：计数 1，未达阈值不进冷却`() {
        val s = fail(CooldownSnapshot.idle())
        assertEquals(1, s.counter.count)
        assertFalse(s.inCooldown(1_000L))
    }

    @Test
    fun `失败 3 次：达阈值进冷却，剩余为正`() {
        val s = (1..3).fold(CooldownSnapshot.idle()) { acc, _ -> fail(acc) }
        assertEquals(3, s.counter.count)
        assertTrue(s.inCooldown(1_000L))
        assertTrue(s.remaining(1_000L) > 0L)
    }

    @Test
    fun `成功清零：连败 3 次后成功，计数 0、冷却作废`() {
        val cooled = (1..3).fold(CooldownSnapshot.idle()) { acc, _ -> fail(acc) }
        val s = CooldownSnapshot.applySuccess(cooled)
        assertEquals(0, s.counter.count)
        assertEquals(0L, s.cooldownUntilMs)
        assertFalse(s.inCooldown(5_000L))
    }

    @Test
    fun `退避窗口：阈值档基础窗口，多败一档翻倍`() {
        assertEquals(CooldownPolicy.BASE_COOLDOWN_MS, CooldownPolicy.cooldownWindowMs(3))
        assertEquals(CooldownPolicy.BASE_COOLDOWN_MS * 2, CooldownPolicy.cooldownWindowMs(4))
        assertEquals(CooldownPolicy.BASE_COOLDOWN_MS * 4, CooldownPolicy.cooldownWindowMs(5))
    }

    @Test
    fun `退避封顶：极大连败窗口不超过上限`() {
        assertEquals(CooldownPolicy.MAX_COOLDOWN_MS, CooldownPolicy.cooldownWindowMs(99))
    }

    @Test
    fun `边界钳制：负失败次数归 0，极大值钳上界，不抛异常`() {
        assertEquals(0, FailureCounter.of(-5).count)
        assertEquals(FailureCounter.MAX_FAILURES, FailureCounter.of(10_000).count)
    }

    @Test
    fun `时间窗边界：截止时刻相等视为已出窗；早于截止仍在窗内；超窗剩余归 0`() {
        val until = 5_000L
        assertFalse(CooldownClock.isInCooldown(until, 5_000L))
        assertTrue(CooldownClock.isInCooldown(until, 4_999L))
        assertEquals(0L, CooldownClock.remainingMs(until, 6_000L))
    }

    @Test
    fun `成功作废在途冷却：成功后任意时刻均不在冷却`() {
        val cooled = (1..3).fold(CooldownSnapshot.idle()) { acc, _ -> fail(acc) }
        val s = CooldownSnapshot.applySuccess(cooled)
        assertFalse(s.inCooldown(0L))
        assertFalse(s.inCooldown(99_999L))
    }

    @Test
    fun `确定性：同输入两次归约快照计数与截止时刻逐项相等`() {
        val first = fail(CooldownSnapshot.idle())
        val second = fail(CooldownSnapshot.idle())
        assertEquals(first.counter.count, second.counter.count)
        assertEquals(first.cooldownUntilMs, second.cooldownUntilMs)
    }

    @Test
    fun `未达阈值失败不开冷却窗：cooldownUntilMs 为 0`() {
        val s = fail(fail(CooldownSnapshot.idle()))
        assertEquals(0L, s.cooldownUntilMs)
    }

    @Test
    fun `冷却结束判定：hasElapsed 与在窗判定互反`() {
        val until = 3_000L
        assertTrue(CooldownClock.hasElapsed(until, 3_000L))
        assertFalse(CooldownClock.hasElapsed(until, 2_999L))
    }
}
