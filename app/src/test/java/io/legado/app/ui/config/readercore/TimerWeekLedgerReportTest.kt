package io.legado.app.ui.config.readercore

import io.legado.app.core.host.readingtimer.TimerStage
import io.legado.app.core.port.ClockPort
import io.legado.app.ui.config.readercore.bridge.ReadingTimerBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 周账视图入口单测：经 [ReadingTimerBridge] 对 core `readingtimer` Host 做行为断言。
 *
 * 四类覆盖：
 *  - 空态：未起读时 stage Empty、周账为空、丢弃 / 封顶计数全零；
 *  - 边界：<30s 短段 core 丢弃但 app 全量入账；>4h 开口段 core 封顶、app 不封顶；
 *    跨周片段按自然周切成两段；
 *  - 桥确实被调：事件经桥进入 Host，事件总数 / 成功数可观测；
 *  - 两套账并排：app 区间累加与 core 账本累计互不覆盖。
 *
 * 数值按 core 实现真实输出手算；整数计数全等比对，改坏即红。
 */
class TimerWeekLedgerReportTest {

    private class FakeClock(var now: Long) : ClockPort {
        override fun nowMillis(): Long = now
    }

    private val dayMs: Long = 86_400_000L

    @Test
    fun `fresh bridge starts empty with zero accounts`() {
        val bridge = ReadingTimerBridge(FakeClock(0L))
        assertEquals(TimerStage.Empty, bridge.stage())
        assertTrue(bridge.weekly().isEmpty())
        assertEquals(0L, bridge.accumulatedMs())
        assertEquals(0L, bridge.hostAccumulatedMs())
        val stats = bridge.stats().snapshot()
        assertEquals(0, stats["droppedCount"])
        assertEquals(0, stats["cappedCount"])
    }

    @Test
    fun `short segment under thirty seconds dropped by core but booked in app ledger`() {
        val clock = FakeClock(1_000_000L)
        val bridge = ReadingTimerBridge(clock)
        bridge.enterForeground()
        clock.now = 1_020_000L
        bridge.leaveBackground()
        // app 口径：20s 非负间隔全量入账。
        assertEquals(20_000L, bridge.accumulatedMs())
        // core 口径：<30s 片段丢弃，core 账本为 0，丢弃计数命中。
        assertEquals(0L, bridge.hostAccumulatedMs())
        assertEquals(1, bridge.stats().snapshot()["droppedCount"])
    }

    @Test
    fun `long segment capped at four hours by core while app keeps full interval`() {
        val clock = FakeClock(0L)
        val bridge = ReadingTimerBridge(clock)
        bridge.enterForeground()
        clock.now = 18_000_000L
        bridge.leaveBackground()
        // core 口径：单段封顶 4h = 14_400_000ms，封顶计数命中。
        assertEquals(14_400_000L, bridge.hostAccumulatedMs())
        assertEquals(1, bridge.stats().snapshot()["cappedCount"])
        // app 口径：无 4h 封顶，5h 全量进 app 账。
        assertEquals(18_000_000L, bridge.accumulatedMs())
    }

    @Test
    fun `cross week segment splits into two week accounts`() {
        val clock = FakeClock(0L)
        val bridge = ReadingTimerBridge(clock)
        // day=4 为周一 00:00；片段跨周界前后各 1h。
        val mondayBoundary = 4 * dayMs
        clock.now = mondayBoundary - 3_600_000L
        bridge.enterForeground()
        clock.now = mondayBoundary + 3_600_000L
        bridge.leaveBackground()
        assertEquals(2, bridge.weekly().size)
        assertEquals(3_600_000L, bridge.weekly().values.first())
        assertEquals(3_600_000L, bridge.weekly().values.last())
    }

    @Test
    fun `bridge dispatches events into core host`() {
        val clock = FakeClock(0L)
        val bridge = ReadingTimerBridge(clock)
        bridge.enterForeground()
        clock.now = 100_000L
        bridge.leaveBackground()
        val stats = bridge.stats().snapshot()
        assertTrue((stats["eventTotal"] ?: 0) >= 2)
        assertTrue((stats["successCount"] ?: 0) >= 1)
        assertEquals(TimerStage.Ready, bridge.stage())
    }
}
