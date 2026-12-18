package io.legado.app.ui.map.fallback

import io.legado.app.core.port.ClockPort
import io.legado.app.core.port.FakeLogPort
import io.legado.app.core.port.LogPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地图 2D 水墨兜底状态机单测（纯 JVM，只用 org.junit 与 java 固定值，不依赖 Android / Compose）。
 *
 * 覆盖规格 MAP-FALLBACK-01 / MAP-INK-01 断言：
 * 不可用切水墨、重试成功恢复、连续失败用尽保持水墨不崩、探活抛错收口、计数口径、
 * 空白屏守卫、手动水墨模式与自动兜底分源、退避档位夹取。断言全部真实取值，无 assume 跳过。
 */
class MapFallbackControllerTest {

    private class FakeClock(var now: Long) : ClockPort {
        override fun nowMillis(): Long = now
    }

    private class FakeScheduler : FallbackRetryScheduler {
        val pending = mutableListOf<Pair<Long, () -> Unit>>()
        var cancelCalls: Int = 0
            private set

        override fun scheduleRetry(delayMillis: Long, action: () -> Unit) {
            pending.add(delayMillis to action)
        }

        override fun cancelPending() {
            pending.clear()
            cancelCalls += 1
        }

        /** 到点回调：执行最近一次排队的重试动作。 */
        fun firePending() {
            val action = pending.removeLastOrNull()?.second ?: return
            action()
        }
    }

    private class FixedProbe(
        var status: BackendStatus,
        var throwOnProbe: Boolean = false,
    ) : BackendProbe {
        override fun probe(): BackendStatus {
            if (throwOnProbe) throw IllegalStateException("probe boom")
            return status
        }
    }

    private fun controller(
        probe: BackendProbe,
        scheduler: FakeScheduler = FakeScheduler(),
        backoff: FallbackBackoff = FallbackBackoff.DEFAULT,
        logger: LogPort = FakeLogPort(),
        clock: ClockPort = FakeClock(0L),
    ) = MapFallbackController(
        probe = probe,
        scheduler = scheduler,
        clock = clock,
        logger = logger,
        backoff = backoff,
    )

    @Test
    fun `unavailable probe switches to ink fallback and records trigger`() {
        val probe = FixedProbe(BackendStatus.UNAVAILABLE)
        val scheduler = FakeScheduler()
        val c = controller(probe, scheduler)

        c.evaluate()

        val snap = c.snapshot()
        assertEquals(MapFallbackState.INK_FALLBACK, snap.state)
        assertEquals(MapFallbackSource.AUTO, snap.source)
        assertEquals(FALLBACK_PROMPT_AUTO, snap.message)
        assertEquals(1, c.metrics().triggerCount)
        assertEquals(1, scheduler.pending.size)
    }

    @Test
    fun `retry success recovers to normal and records recovery`() {
        val probe = FixedProbe(BackendStatus.UNAVAILABLE)
        val scheduler = FakeScheduler()
        val c = controller(probe, scheduler)
        c.evaluate()
        probe.status = BackendStatus.AVAILABLE

        scheduler.firePending()

        val snap = c.snapshot()
        assertEquals(MapFallbackState.NORMAL, snap.state)
        assertEquals(1, c.metrics().recoveryCount)
        assertTrue(scheduler.pending.isEmpty())
    }

    @Test
    fun `consecutive failures beyond max attempts stay ink and exhaust without crash`() {
        val backoff = FallbackBackoff(800L, 1.6, 8_000L, maxAttempts = 2)
        val probe = FixedProbe(BackendStatus.UNAVAILABLE)
        val scheduler = FakeScheduler()
        val c = controller(probe, scheduler, backoff)

        c.evaluate()
        scheduler.firePending()
        scheduler.firePending()

        val snap = c.snapshot()
        assertEquals(MapFallbackState.INK_FALLBACK, snap.state)
        assertTrue(snap.exhausted)
        assertEquals(FALLBACK_PROMPT_EXHAUSTED, snap.message)
        assertTrue(scheduler.pending.isEmpty())
        assertEquals(2, c.metrics().consecutiveFailureCount)
    }

    @Test
    fun `probe exception treated unavailable and counted without throwing`() {
        val probe = FixedProbe(BackendStatus.UNAVAILABLE, throwOnProbe = true)
        val c = controller(probe)

        var thrown: Throwable? = null
        try {
            c.evaluate()
        } catch (t: Throwable) {
            thrown = t
        }

        assertEquals(null, thrown)
        assertEquals(MapFallbackState.INK_FALLBACK, c.snapshot().state)
        assertEquals(1, c.metrics().exceptionCount)
    }

    @Test
    fun `trigger and recovery counters match the evaluate sequence`() {
        val probe = FixedProbe(BackendStatus.UNAVAILABLE)
        val c = controller(probe)

        c.evaluate()
        probe.status = BackendStatus.AVAILABLE
        c.evaluate()
        probe.status = BackendStatus.UNAVAILABLE
        c.evaluate()
        probe.status = BackendStatus.AVAILABLE
        c.evaluate()

        val m = c.metrics()
        assertEquals(2, m.triggerCount)
        assertEquals(2, m.recoveryCount)
        assertEquals(4, m.probeCount)
        assertEquals(2, m.failureCount)
    }

    @Test
    fun `blank screen guard: ink states carry non blank message, normal carries empty`() {
        val probe = FixedProbe(BackendStatus.AVAILABLE)
        val c = controller(probe)
        assertEquals("", c.snapshot().message)

        probe.status = BackendStatus.UNAVAILABLE
        c.evaluate()
        assertTrue(c.snapshot().message.isNotBlank())
    }

    @Test
    fun `user selected ink mode survives an available probe and exits cleanly`() {
        val probe = FixedProbe(BackendStatus.AVAILABLE)
        val c = controller(probe)

        c.enterUserInkMode()
        assertEquals(MapFallbackSource.USER_SELECTED, c.snapshot().source)
        assertEquals(MapFallbackState.INK_FALLBACK, c.snapshot().state)
        assertEquals(FALLBACK_PROMPT_USER, c.snapshot().message)

        c.evaluate()
        assertEquals(MapFallbackState.INK_FALLBACK, c.snapshot().state)

        c.exitUserInkMode()
        assertEquals(MapFallbackState.NORMAL, c.snapshot().state)
        assertEquals(MapFallbackSource.AUTO, c.snapshot().source)
    }

    @Test
    fun `retry timer resolves through retrying state and records failure`() {
        val probe = FixedProbe(BackendStatus.UNAVAILABLE)
        val scheduler = FakeScheduler()
        val c = controller(probe, scheduler)
        c.evaluate()

        c.onRetryTimer()

        val snap = c.snapshot()
        assertFalse(snap.state == MapFallbackState.NORMAL)
        assertEquals(1, c.metrics().consecutiveFailureCount)
    }

    @Test
    fun `backoff delay scales by factor and clamps to max`() {
        val backoff = FallbackBackoff(1_000L, 2.0, 4_000L, maxAttempts = 5)
        assertEquals(1_000L, backoff.delayFor(1))
        assertEquals(2_000L, backoff.delayFor(2))
        assertEquals(4_000L, backoff.delayFor(4))
    }
}
