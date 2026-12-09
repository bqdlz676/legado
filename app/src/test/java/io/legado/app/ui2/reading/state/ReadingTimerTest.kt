package io.legado.app.ui2.reading.state

import io.legado.app.core.host.readingtimer.TimerStage
import io.legado.app.core.port.ClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读计时桥接行为单测：经 [ReadingTimerBridge] 对 core 计时状态机做断言。
 * 断言对象为累计时长 / 周账 / 计数 / 状态枚举 / 前台标记，数值按 core 实现真实输出
 * 手算得出，改坏行为即变红，不做子串放宽。
 */
class ReadingTimerTest {

    /** 可进退的测试时钟：绕开系统墙钟，时刻由用例固定 / 推进。 */
    private class ControllableClock(var millis: Long) : ClockPort {
        override fun nowMillis(): Long = millis
    }

    private val dayMs: Long = 86_400_000L

    private fun bridge(clock: ControllableClock) = ReadingTimerBridge(clock)

    @Test
    fun `fresh session starts empty`() {
        val bridge = bridge(ControllableClock(0L))
        assertEquals(TimerStage.Empty, bridge.stage())
        assertEquals(0L, bridge.snapshot().accumulatedMs)
        assertTrue(bridge.weekly().isEmpty())
    }

    @Test
    fun `foreground then background books segment`() {
        val clock = ControllableClock(1_000_000L)
        val bridge = bridge(clock)
        bridge.enterForeground()
        clock.millis = 1_600_000L
        bridge.leaveBackground()

        assertEquals(600_000L, bridge.snapshot().accumulatedMs)
        assertFalse(bridge.snapshot().foreground)
        assertEquals(TimerStage.Ready, bridge.stage())
    }

    @Test
    fun `background while background is rejected`() {
        val bridge = bridge(ControllableClock(1_000L))
        bridge.leaveBackground()

        assertEquals(1, bridge.stats().rejectedCount)
        assertEquals(0L, bridge.snapshot().accumulatedMs)
    }

    @Test
    fun `heartbeat is idempotent and does not mutate accounts`() {
        val clock = ControllableClock(0L)
        val bridge = bridge(clock)
        bridge.enterForeground()

        clock.millis = 500_000L
        val first = bridge.heartbeat()
        val second = bridge.heartbeat()

        assertEquals(first, second)
        assertEquals(0L, bridge.snapshot().accumulatedMs)
        assertTrue(bridge.snapshot().foreground)
    }

    @Test
    fun `short segment under thirty seconds is dropped`() {
        val clock = ControllableClock(1_000_000L)
        val bridge = bridge(clock)
        bridge.enterForeground()
        clock.millis = 1_020_000L
        bridge.leaveBackground()

        assertEquals(1, bridge.stats().droppedCount)
        assertEquals(0L, bridge.snapshot().accumulatedMs)
        assertEquals(TimerStage.Degraded, bridge.stage())
    }

    @Test
    fun `single session capped at four hours`() {
        val clock = ControllableClock(0L)
        val bridge = bridge(clock)
        bridge.enterForeground()
        clock.millis = 18_000_000L
        bridge.leaveBackground()

        assertEquals(14_400_000L, bridge.snapshot().accumulatedMs)
        assertEquals(1, bridge.stats().cappedCount)
    }

    @Test
    fun `cross week segment split into two week accounts`() {
        val mondayBoundary = 4 * dayMs
        val start = mondayBoundary - 3_600_000L
        val end = mondayBoundary + 3_600_000L
        val clock = ControllableClock(start)
        val bridge = bridge(clock)
        bridge.enterForeground()
        clock.millis = end
        bridge.leaveBackground()

        assertEquals(2, bridge.weekly().size)
        assertEquals(3_600_000L, bridge.weekly().values.first())
        assertEquals(3_600_000L, bridge.weekly().values.last())
        assertEquals(7_200_000L, bridge.snapshot().accumulatedMs)
    }

    @Test
    fun `flush books open segment and stays foreground`() {
        val clock = ControllableClock(0L)
        val bridge = bridge(clock)
        bridge.enterForeground()
        clock.millis = 1_000_000L
        bridge.heartbeat()
        bridge.flush()

        assertEquals(1_000_000L, bridge.snapshot().accumulatedMs)
        assertTrue(bridge.snapshot().foreground)
        assertEquals(1, bridge.weekly().size)
    }

    @Test
    fun `elapsed minutes conversion floors and clamps negative`() {
        assertEquals(10, ReadingTimer.minutesOf(600_000L))
        assertEquals(1, ReadingTimer.minutesOf(60_000L))
        assertEquals(0, ReadingTimer.minutesOf(59_999L))
        assertEquals(0, ReadingTimer.minutesOf(-1L))
    }
}
