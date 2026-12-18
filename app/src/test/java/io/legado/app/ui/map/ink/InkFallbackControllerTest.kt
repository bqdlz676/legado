package io.legado.app.ui.map.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MAP-INK-01 2D 水墨兜底状态机单测（纯 JVM，只用 org.junit 与 java 固定值，不依赖 Android / Compose）。
 *
 * 覆盖规格断言：GL 丢失同帧出水墨 + 提示；恢复后自动回 3D；用户水墨选择优先；
 * 失败保持水墨不空白；退避 / 上限确定性；幂等边界；调度通道异常收口。断言全部真实取值，无 assume 跳过。
 */
class InkFallbackControllerTest {

    /** 内存版调度器：收排队回调，供断言与手动到点触发。 */
    private class FakeScheduler(
        private val throwOnSchedule: Boolean = false,
    ) : InkRetryScheduler {
        val pending = mutableListOf<Pair<Long, () -> Unit>>()
        var cancelCalls: Int = 0
            private set

        override fun scheduleRetry(delayMillis: Long, action: () -> Unit) {
            if (throwOnSchedule) throw IllegalStateException("scheduler boom")
            pending.add(delayMillis to action)
        }

        override fun cancelPending() {
            pending.clear()
            cancelCalls += 1
        }

        /** 到点回调：执行最近一次排队的重试动作。 */
        fun firePending() {
            pending.removeLastOrNull()?.second?.invoke()
        }
    }

    private fun controller(
        backoff: InkBackoff = InkBackoff.DEFAULT,
        scheduler: FakeScheduler = FakeScheduler(),
    ) = InkFallbackController(scheduler = scheduler, backoff = backoff)

    @Test
    fun `initial state is globe 3d with no hint`() {
        val c = controller()
        val snap = c.snapshot()
        assertEquals(UserMode.GLOBE_3D, snap.userMode)
        assertEquals(EffectiveMode.GLOBE_3D, snap.effective)
        assertEquals(InkHint.NONE, snap.hint)
        assertEquals(0, snap.retryAttempt)
        assertFalse(snap.degraded)
        assertFalse(snap.pendingRetry)
        assertEquals("", snap.message)
    }

    @Test
    fun `gl lost same frame switches to ink and shows auto retry hint`() {
        val scheduler = FakeScheduler()
        val c = controller(scheduler = scheduler)

        c.onGlLost()

        val snap = c.snapshot()
        assertEquals(EffectiveMode.INK, snap.effective)
        assertEquals(InkHint.AUTO_RETRY, snap.hint)
        assertEquals(INK_PROMPT_AUTO_RETRY, snap.message)
        assertTrue(snap.pendingRetry)
        assertEquals(1, scheduler.pending.size)
    }

    @Test
    fun `retry success recovers to globe 3d and clears hint`() {
        val scheduler = FakeScheduler()
        val c = controller(scheduler = scheduler)
        c.onGlLost()

        scheduler.firePending()
        c.onRetryResult(success = true)

        val snap = c.snapshot()
        assertEquals(EffectiveMode.GLOBE_3D, snap.effective)
        assertEquals(InkHint.NONE, snap.hint)
        assertEquals("", snap.message)
        assertFalse(snap.pendingRetry)
        assertTrue(scheduler.pending.isEmpty())
        assertEquals(0, snap.retryAttempt)
    }

    @Test
    fun `user ink mode gl loss does not report degrade`() {
        val scheduler = FakeScheduler()
        val c = controller(scheduler = scheduler)
        c.onUserSelectInk()

        c.onGlLost()

        val snap = c.snapshot()
        assertEquals(UserMode.INK, snap.userMode)
        assertEquals(EffectiveMode.INK, snap.effective)
        assertEquals(InkHint.USER_INK, snap.hint)
        assertEquals(INK_PROMPT_USER, snap.message)
        assertTrue(scheduler.pending.isEmpty())
        assertFalse(snap.degraded)
    }

    @Test
    fun `consecutive failures exhaust and keep ink without blank`() {
        val backoff = InkBackoff(800L, 1.6, 8_000L, maxAttempts = 2)
        val scheduler = FakeScheduler()
        val c = controller(backoff = backoff, scheduler = scheduler)

        c.onGlLost()
        scheduler.firePending()
        c.onRetryResult(success = false)
        scheduler.firePending()
        c.onRetryResult(success = false)

        val snap = c.snapshot()
        assertEquals(EffectiveMode.INK, snap.effective)
        assertTrue(snap.degraded)
        assertEquals(InkHint.EXHAUSTED, snap.hint)
        assertEquals(INK_PROMPT_EXHAUSTED, snap.message)
        assertTrue(scheduler.pending.isEmpty())
    }

    @Test
    fun `backoff delay is deterministic monotonic and clamped`() {
        val a = InkBackoff.DEFAULT
        val b = InkBackoff.DEFAULT
        assertEquals(a.delayFor(1), b.delayFor(1))
        assertEquals(a.delayFor(2), b.delayFor(2))
        assertTrue(a.delayFor(1) <= a.delayFor(2))
        assertTrue(a.delayFor(2) <= a.delayFor(3))
        assertTrue(a.delayFor(3) <= InkBackoff.DEFAULT.maxDelayMillis)
    }

    @Test
    fun `retry success does not kick user out of ink`() {
        val scheduler = FakeScheduler()
        val c = controller(scheduler = scheduler)
        c.onUserSelectInk()
        c.onGlLost()

        scheduler.firePending()
        c.onRetryResult(success = true)

        val snap = c.snapshot()
        assertEquals(UserMode.INK, snap.userMode)
        assertEquals(EffectiveMode.INK, snap.effective)
        assertEquals(InkHint.USER_INK, snap.hint)
        assertEquals(INK_PROMPT_USER, snap.message)
    }

    @Test
    fun `user switches to 3d but gl unavailable stays ink with light hint`() {
        val scheduler = FakeScheduler()
        val c = controller(scheduler = scheduler)
        c.onGlLost()

        c.onUserSelect3D(glAvailable = false)

        val snap = c.snapshot()
        assertEquals(UserMode.GLOBE_3D, snap.userMode)
        assertEquals(EffectiveMode.INK, snap.effective)
        assertEquals(InkHint.UNAVAILABLE_STILL, snap.hint)
        assertEquals(INK_PROMPT_UNAVAILABLE, snap.message)
        assertTrue(snap.pendingRetry)
    }

    @Test
    fun `user switches to 3d gl available recovers`() {
        val scheduler = FakeScheduler()
        val c = controller(scheduler = scheduler)
        c.onGlLost()

        c.onUserSelect3D(glAvailable = true)

        val snap = c.snapshot()
        assertEquals(EffectiveMode.GLOBE_3D, snap.effective)
        assertEquals(InkHint.NONE, snap.hint)
        assertTrue(scheduler.pending.isEmpty())
    }

    @Test
    fun `retry result failure in 3d state is idempotent noop`() {
        val c = controller()

        c.onRetryResult(success = false)
        c.onRetryResult(success = true)

        val snap = c.snapshot()
        assertEquals(EffectiveMode.GLOBE_3D, snap.effective)
        assertEquals(InkHint.NONE, snap.hint)
        assertEquals(0, snap.retryAttempt)
        assertFalse(snap.degraded)
    }

    @Test
    fun `retry tick without pending is noop`() {
        val c = controller()

        c.onRetryTick()

        val snap = c.snapshot()
        assertEquals(EffectiveMode.GLOBE_3D, snap.effective)
        assertFalse(snap.pendingRetry)
        assertFalse(snap.degraded)
    }

    @Test
    fun `exhausted state survives further events without blank`() {
        val backoff = InkBackoff(800L, 1.6, 8_000L, maxAttempts = 1)
        val scheduler = FakeScheduler()
        val c = controller(backoff = backoff, scheduler = scheduler)
        c.onGlLost()
        scheduler.firePending()
        c.onRetryResult(success = false)

        c.onRetryTick()
        c.onRetryResult(success = true)
        c.onRetryResult(success = false)

        val snap = c.snapshot()
        assertEquals(EffectiveMode.INK, snap.effective)
        assertTrue(snap.degraded)
        assertEquals(INK_PROMPT_EXHAUSTED, snap.message)
        assertTrue(scheduler.pending.isEmpty())
    }

    @Test
    fun `second gl loss after recovery resets attempt`() {
        val scheduler = FakeScheduler()
        val c = controller(scheduler = scheduler)
        c.onGlLost()
        scheduler.firePending()
        c.onRetryResult(success = true)

        c.onGlLost()

        val snap = c.snapshot()
        assertEquals(EffectiveMode.INK, snap.effective)
        assertEquals(0, snap.retryAttempt)
        assertFalse(snap.degraded)
        assertEquals(1, scheduler.pending.size)
    }

    @Test
    fun `single failure schedules next retry within backoff limit`() {
        val scheduler = FakeScheduler()
        val c = controller(scheduler = scheduler)
        c.onGlLost()
        scheduler.firePending()

        c.onRetryResult(success = false)

        val snap = c.snapshot()
        assertEquals(EffectiveMode.INK, snap.effective)
        assertEquals(1, snap.retryAttempt)
        assertFalse(snap.degraded)
        assertEquals(InkHint.AUTO_RETRY, snap.hint)
        assertEquals(1, scheduler.pending.size)
        val nextDelay = scheduler.pending.last().first
        assertTrue(nextDelay in InkBackoff.DEFAULT.baseDelayMillis..InkBackoff.DEFAULT.maxDelayMillis)
    }

    @Test
    fun `scheduler throw on schedule keeps ink without propagating`() {
        val scheduler = FakeScheduler(throwOnSchedule = true)
        val c = controller(scheduler = scheduler)

        c.onGlLost()

        val snap = c.snapshot()
        assertEquals(EffectiveMode.INK, snap.effective)
        assertEquals(InkHint.AUTO_RETRY, snap.hint)
        assertTrue(snap.degraded)
        assertFalse(snap.pendingRetry)
    }

    @Test
    fun `backoff delay clamps to max delay`() {
        val backoff = InkBackoff(baseDelayMillis = 500L, factor = 2.0, maxDelayMillis = 2_000L, maxAttempts = 3)
        val delayed = backoff.delayFor(20)
        assertTrue(delayed <= 2_000L)
        assertTrue(delayed >= 500L)
    }

    @Test
    fun `user select ink cancels pending retry`() {
        val scheduler = FakeScheduler()
        val c = controller(scheduler = scheduler)
        c.onGlLost()

        c.onUserSelectInk()

        val snap = c.snapshot()
        assertEquals(EffectiveMode.INK, snap.effective)
        assertEquals(InkHint.USER_INK, snap.hint)
        assertTrue(scheduler.pending.isEmpty())
        assertEquals(1, scheduler.cancelCalls)
    }
}
