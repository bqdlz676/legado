package io.legado.app.ui.config.readercore

import io.legado.app.core.host.readingtimer.TimerStage
import io.legado.app.core.port.ClockPort
import io.legado.app.ui.config.readercore.bridge.ReadingTimerBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读计时桥接缝单测：经 [ReadingTimerBridge] 对 core 计时状态机做行为断言。
 *
 * 三类等价断言：
 *  - app 行为不变：默认阈值（短段 0s 丢弃、无 4h 封顶）下，非负间隔全量进 app 账；
 *  - 确实走 core：事件经桥进入 Host，core 账本 / 丢弃 / 封顶 / 拒绝计数可观测；
 *  - 边界换算正确：负时间戳 / 时间倒流 / 重复前台被 core 驳回，心跳幂等。
 */
class ReadingTimerBridgeTest {

    private class FakeClock(var now: Long) : ClockPort {
        override fun nowMillis(): Long = now
    }

    @Test
    fun `short segment is fully booked in app ledger while core drops it`() {
        val clock = FakeClock(1_000_000L)
        val bridge = ReadingTimerBridge(clock)
        bridge.enterForeground()
        clock.now = 1_020_000L
        bridge.leaveBackground()
        // app 口径：20s 非负间隔全量入账（minSegmentMs=0 默认）。
        assertEquals(20_000L, bridge.accumulatedMs())
        // core 口径：<30s 片段被 core 丢弃，core 账本为 0，丢弃计数可观测。
        assertEquals(0L, bridge.hostAccumulatedMs())
        assertEquals(1, bridge.stats().snapshot()["droppedCount"])
    }

    @Test
    fun `clean segment books into both ledgers and core reports ready`() {
        val clock = FakeClock(0L)
        val bridge = ReadingTimerBridge(clock)
        bridge.enterForeground()
        clock.now = 100_000L
        bridge.leaveBackground()
        assertEquals(100_000L, bridge.accumulatedMs())
        assertEquals(100_000L, bridge.hostAccumulatedMs())
        assertEquals(TimerStage.Ready, bridge.stage())
        assertTrue((bridge.stats().snapshot()["eventTotal"] ?: 0) >= 2)
    }

    @Test
    fun `heartbeat is idempotent and does not mutate accounts`() {
        val clock = FakeClock(0L)
        val bridge = ReadingTimerBridge(clock)
        bridge.enterForeground()
        val first = bridge.heartbeat()
        val second = bridge.heartbeat()
        assertEquals(first, second)
        assertEquals(0L, bridge.hostAccumulatedMs())
        assertTrue(bridge.snapshot().foreground)
    }

    @Test
    fun `negative timestamp enters failed stage`() {
        val clock = FakeClock(-5L)
        val bridge = ReadingTimerBridge(clock)
        bridge.enterForeground()
        assertEquals(TimerStage.Failed, bridge.stage())
        assertEquals(1, bridge.stats().snapshot()["rejectedCount"])
    }

    @Test
    fun `double foreground is rejected by core`() {
        val clock = FakeClock(0L)
        val bridge = ReadingTimerBridge(clock)
        bridge.enterForeground()
        clock.now = 1_000L
        bridge.enterForeground()
        assertEquals(1, bridge.stats().snapshot()["rejectedCount"])
        assertTrue(bridge.snapshot().foreground)
    }

    @Test
    fun `custom cap and min segment thresholds are honored in app ledger`() {
        val clock = FakeClock(0L)
        // 构造缝注入：短段 60s 丢弃、单段封顶 100_000ms。
        val bridge = ReadingTimerBridge(
            clock = clock,
            minSegmentMs = 60_000L,
            capMs = 100_000L,
        )
        bridge.enterForeground()
        clock.now = 30_000L
        bridge.leaveBackground()
        // 30s < 60s 短段：app 账不入账。
        assertEquals(0L, bridge.accumulatedMs())
        bridge.enterForeground()
        clock.now = 200_000L
        bridge.leaveBackground()
        // 200s 超 100s 封顶：app 账只记 100_000ms。
        assertEquals(100_000L, bridge.accumulatedMs())
    }
}
