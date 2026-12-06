package io.legado.app.core.host.readingtimer

import io.legado.app.core.host.readingtimer.ReadingTimerHost
import io.legado.app.core.host.readingtimer.TimerEvent
import io.legado.app.core.host.readingtimer.TimerStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读计时状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 所有时间戳用固定 epoch 毫秒，不读系统时钟。
 */
class ReadingTimerHostTest {

    private val dayMs: Long = 86_400_000L

    /** day=4 满足 (4+3) mod 7 == 0，即一个周一 00:00；用于跨周切片专测。 */
    private val mondayBoundary: Long = 4 * dayMs

    @Test
    fun `foreground then background books segment`() {
        val h = ReadingTimerHost()
        h.dispatch(TimerEvent.Foreground(1_000_000L))
        h.dispatch(TimerEvent.Background(1_600_000L))
        assertEquals(600_000L, h.state.accumulatedMs)
        assertFalse(h.state.foreground)
        assertEquals(TimerStage.Ready, h.stage)
    }

    @Test
    fun `background while background is rejected`() {
        val h = ReadingTimerHost()
        h.dispatch(TimerEvent.Background(1_000L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0L, h.state.accumulatedMs)
    }

    @Test
    fun `tick is idempotent and does not mutate accounts`() {
        val h = ReadingTimerHost()
        h.dispatch(TimerEvent.Foreground(0L))
        val first = h.tick(500_000L)
        val second = h.tick(500_000L)
        assertEquals(first, second)
        assertEquals(0L, h.state.accumulatedMs)
        assertTrue(h.state.foreground)
    }

    @Test
    fun `short segment under thirty seconds is dropped`() {
        val h = ReadingTimerHost()
        h.dispatch(TimerEvent.Foreground(1_000_000L))
        h.dispatch(TimerEvent.Background(1_020_000L))
        assertEquals(1, h.stats.droppedCount)
        assertEquals(0L, h.state.accumulatedMs)
        assertEquals(TimerStage.Degraded, h.stage)
    }

    @Test
    fun `single session capped at four hours`() {
        val h = ReadingTimerHost()
        h.dispatch(TimerEvent.Foreground(0L))
        h.dispatch(TimerEvent.Background(18_000_000L))
        assertEquals(14_400_000L, h.state.accumulatedMs)
        assertEquals(1, h.stats.cappedCount)
    }

    @Test
    fun `cross week segment split into two week accounts`() {
        val h = ReadingTimerHost()
        val start = mondayBoundary - 3_600_000L
        val end = mondayBoundary + 3_600_000L
        h.dispatch(TimerEvent.Foreground(start))
        h.dispatch(TimerEvent.Background(end))
        assertEquals(2, h.weekly.size)
        assertEquals(3_600_000L, h.weekly.values.first())
        assertEquals(3_600_000L, h.weekly.values.last())
        assertEquals(7_200_000L, h.state.accumulatedMs)
    }

    @Test
    fun `same week segment keeps single week account`() {
        val h = ReadingTimerHost()
        h.dispatch(TimerEvent.Foreground(1_000_000L))
        h.dispatch(TimerEvent.Background(2_000_000L))
        assertEquals(1, h.weekly.size)
    }

    @Test
    fun `fresh host starts empty`() {
        val h = ReadingTimerHost()
        assertEquals(TimerStage.Empty, h.stage)
        assertEquals(0L, h.state.accumulatedMs)
        assertTrue(h.weekly.isEmpty())
    }

    @Test
    fun `degraded after drop and ready after clean segment`() {
        val drop = ReadingTimerHost()
        drop.dispatch(TimerEvent.Foreground(0L))
        drop.dispatch(TimerEvent.Background(10_000L))
        assertEquals(TimerStage.Degraded, drop.stage)

        val clean = ReadingTimerHost()
        clean.dispatch(TimerEvent.Foreground(0L))
        clean.dispatch(TimerEvent.Background(100_000L))
        assertEquals(TimerStage.Ready, clean.stage)
    }

    @Test
    fun `backwards clock enters failed`() {
        val h = ReadingTimerHost()
        h.dispatch(TimerEvent.Foreground(1_000L))
        h.dispatch(TimerEvent.Background(500L))
        assertEquals(TimerStage.Failed, h.stage)
    }

    @Test
    fun `flush books open segment and stays foreground`() {
        val h = ReadingTimerHost()
        h.dispatch(TimerEvent.Foreground(0L))
        h.dispatch(TimerEvent.Tick(1_000_000L))
        h.dispatch(TimerEvent.Flush)
        assertEquals(1_000_000L, h.state.accumulatedMs)
        assertTrue(h.state.foreground)
        assertEquals(1, h.weekly.size)
    }

    @Test
    fun `double foreground is rejected`() {
        val h = ReadingTimerHost()
        h.dispatch(TimerEvent.Foreground(0L))
        h.dispatch(TimerEvent.Foreground(1_000L))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative timestamp enters failed`() {
        val h = ReadingTimerHost()
        h.dispatch(TimerEvent.Foreground(-5L))
        assertEquals(TimerStage.Failed, h.stage)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = ReadingTimerHost()
        h.dispatch(TimerEvent.Foreground(0L))
        h.dispatch(TimerEvent.Background(100_000L))
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(0, snap["cappedCount"])
        assertEquals(0, snap["droppedCount"])
    }
}
