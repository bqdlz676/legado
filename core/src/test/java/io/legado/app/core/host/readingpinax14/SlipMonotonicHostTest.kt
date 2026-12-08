package io.legado.app.core.host.readingpinax14

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * readingpinax14 图钉滑标单调段状态机纯 JVM 单测。
 *
 * 判据回源 W633：slips [0,36]；窗口上限 5，每步扫窗口求最长严格递增连续段 runLen，
 * scoreMilli = runLen * 2000；Reset 清窗口；越界钳制后入窗。
 * 断言按字段全等比对，改坏即红。
 */
class SlipMonotonicHostTest {

    // 空态：lastValue 0、runLen 1、windowCount 0、scoreMilli 2000，事件总数 0，键序固定。
    @Test
    fun `rp14 empty state baseline and keys`() {
        val host = SlipMonotonicHost()
        assertEquals(0, host.state().lastValue)
        assertEquals(1, host.state().runLen)
        assertEquals(0, host.state().windowCount)
        assertEquals(2000, host.state().scoreMilli)
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("lastValue", "runLen", "windowCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 单样本：窗口一条，严格递增段长度 1，得分 2000。
    @Test
    fun `rp14 single sample runLen one`() {
        val host = SlipMonotonicHost()
        host.dispatch(SlipMonotonicEvent.Push(6))
        assertEquals(6, host.state().lastValue)
        assertEquals(1, host.state().runLen)
        assertEquals(1, host.state().windowCount)
        assertEquals(2000, host.state().scoreMilli)
    }

    // 两次递增：6<12，runLen 2，得分 4000。
    @Test
    fun `rp14 two rising runLen two`() {
        val host = SlipMonotonicHost()
        host.dispatch(SlipMonotonicEvent.Push(6))
        host.dispatch(SlipMonotonicEvent.Push(12))
        assertEquals(12, host.state().lastValue)
        assertEquals(2, host.state().runLen)
        assertEquals(2, host.state().windowCount)
        assertEquals(4000, host.state().scoreMilli)
    }

    // 三次递增：6<12<18，runLen 3，得分 6000。
    @Test
    fun `rp14 three rising runLen three`() {
        val host = SlipMonotonicHost()
        host.dispatch(SlipMonotonicEvent.Push(6))
        host.dispatch(SlipMonotonicEvent.Push(12))
        host.dispatch(SlipMonotonicEvent.Push(18))
        assertEquals(18, host.state().lastValue)
        assertEquals(3, host.state().runLen)
        assertEquals(3, host.state().windowCount)
        assertEquals(6000, host.state().scoreMilli)
    }

    // 权威基准 [6,12,18,9,21,30]：逐步命中 (runLen, scoreMilli, windowCount)。
    @Test
    fun `rp14 baseline sequence per step`() {
        val host = SlipMonotonicHost()
        val sequence = listOf(6, 12, 18, 9, 21, 30)
        val expected = listOf(
            Triple(1, 2000, 1),
            Triple(2, 4000, 2),
            Triple(3, 6000, 3),
            Triple(3, 6000, 4),
            Triple(3, 6000, 5),
            Triple(3, 6000, 5),
        )
        for ((raw, expect) in sequence.zip(expected)) {
            host.dispatch(SlipMonotonicEvent.Push(raw))
            assertEquals(expect.first, host.snapshot()["runLen"])
            assertEquals(expect.second, host.snapshot()["scoreMilli"])
            assertEquals(expect.third, host.snapshot()["windowCount"])
        }
        assertEquals(30, host.state().lastValue)
    }

    // 回落段：30>6 不构成递增，runLen 回到 1，得分 2000。
    @Test
    fun `rp14 fall back runLen one`() {
        val host = SlipMonotonicHost()
        host.dispatch(SlipMonotonicEvent.Push(30))
        host.dispatch(SlipMonotonicEvent.Push(6))
        assertEquals(6, host.state().lastValue)
        assertEquals(1, host.state().runLen)
        assertEquals(2, host.state().windowCount)
        assertEquals(2000, host.state().scoreMilli)
    }

    // 窗口上限：第六条入窗后样本数仍为 5，最旧样本被挤出。
    @Test
    fun `rp14 window caps at five`() {
        val host = SlipMonotonicHost()
        for (raw in listOf(6, 12, 18, 24, 30)) {
            host.dispatch(SlipMonotonicEvent.Push(raw))
        }
        assertEquals(5, host.state().windowCount)
        host.dispatch(SlipMonotonicEvent.Push(3))
        assertEquals(5, host.state().windowCount)
        assertEquals(3, host.state().lastValue)
    }

    // runLen 受窗口长度约束：五连增 runLen 5、得分 10000；第六条滑窗后回落为 4。
    @Test
    fun `rp14 runLen bounded by window five`() {
        val host = SlipMonotonicHost()
        for (raw in listOf(6, 12, 18, 24, 30)) {
            host.dispatch(SlipMonotonicEvent.Push(raw))
        }
        assertEquals(5, host.state().runLen)
        assertEquals(10000, host.state().scoreMilli)
        host.dispatch(SlipMonotonicEvent.Push(3))
        assertEquals(4, host.state().runLen)
        assertEquals(8000, host.state().scoreMilli)
    }

    // 钳制上界：100 钳到 36，slipsClampCount +1，入窗的是钳制后的值。
    @Test
    fun `rp14 clamp upper bound`() {
        val host = SlipMonotonicHost()
        host.dispatch(SlipMonotonicEvent.Push(100))
        assertEquals(36, host.state().lastValue)
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(1, host.state().windowCount)
    }

    // 钳制下界：-5 钳到 0，slipsClampCount +1。
    @Test
    fun `rp14 clamp lower bound`() {
        val host = SlipMonotonicHost()
        host.dispatch(SlipMonotonicEvent.Push(-5))
        assertEquals(0, host.state().lastValue)
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(1, host.state().windowCount)
    }

    // 钳制后的值参与递增：-3 钳 0，再 6/12/18/24 入窗成五连增，runLen 5、得分 10000。
    @Test
    fun `rp14 clamped value enters window`() {
        val host = SlipMonotonicHost()
        for (raw in listOf(-3, 6, 12, 18, 24)) {
            host.dispatch(SlipMonotonicEvent.Push(raw))
        }
        assertEquals(24, host.state().lastValue)
        assertEquals(5, host.state().runLen)
        assertEquals(5, host.state().windowCount)
        assertEquals(10000, host.state().scoreMilli)
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
    }

    // 等值不算严格递增：15,15 第二段不增长，runLen 1。
    @Test
    fun `rp14 equal values not strict`() {
        val host = SlipMonotonicHost()
        host.dispatch(SlipMonotonicEvent.Push(15))
        host.dispatch(SlipMonotonicEvent.Push(15))
        assertEquals(1, host.state().runLen)
        assertEquals(2, host.state().windowCount)
        assertEquals(2000, host.state().scoreMilli)
    }

    // Reset 清窗口：清完回到空态，windowCount 0、runLen 1、得分 2000、lastValue 0。
    @Test
    fun `rp14 reset clears window`() {
        val host = SlipMonotonicHost()
        for (raw in listOf(6, 12, 18)) {
            host.dispatch(SlipMonotonicEvent.Push(raw))
        }
        host.dispatch(SlipMonotonicEvent.Reset)
        assertEquals(0, host.state().windowCount)
        assertEquals(1, host.state().runLen)
        assertEquals(2000, host.state().scoreMilli)
        assertEquals(0, host.state().lastValue)
    }

    // 空态 Reset 算幂等：idempotent +1，success 不加。
    @Test
    fun `rp14 reset on empty idempotent`() {
        val host = SlipMonotonicHost()
        host.dispatch(SlipMonotonicEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // Reset 后重新推入：窗口已清空，新样本单独成段，runLen 1。
    @Test
    fun `rp14 reset then push fresh`() {
        val host = SlipMonotonicHost()
        for (raw in listOf(6, 12, 18)) {
            host.dispatch(SlipMonotonicEvent.Push(raw))
        }
        host.dispatch(SlipMonotonicEvent.Reset)
        host.dispatch(SlipMonotonicEvent.Push(9))
        assertEquals(1, host.state().windowCount)
        assertEquals(1, host.state().runLen)
        assertEquals(2000, host.state().scoreMilli)
        assertEquals(9, host.state().lastValue)
    }

    // 不变式：eventTotal == success + idempotent（本状态机无拒绝路径）。
    @Test
    fun `rp14 invariant event total equals breakdown`() {
        val host = SlipMonotonicHost()
        host.dispatch(SlipMonotonicEvent.Push(6))
        host.dispatch(SlipMonotonicEvent.Push(12))
        host.dispatch(SlipMonotonicEvent.Reset)
        host.dispatch(SlipMonotonicEvent.Push(-1))
        host.dispatch(SlipMonotonicEvent.Push(9))
        val snapshot = host.statsSnapshot()
        assertEquals(
            snapshot["eventTotal"],
            snapshot["successCount"]!! + snapshot["idempotentCount"]!!,
        )
    }

    // 滑窗挤出最旧：[6,12,18,24,30,0] 终窗 [12,18,24,30,0]，最长递增段 4，得分 8000。
    @Test
    fun `rp14 sliding drop oldest`() {
        val host = SlipMonotonicHost()
        for (raw in listOf(6, 12, 18, 24, 30, 0)) {
            host.dispatch(SlipMonotonicEvent.Push(raw))
        }
        assertEquals(5, host.state().windowCount)
        assertEquals(4, host.state().runLen)
        assertEquals(8000, host.state().scoreMilli)
        assertEquals(0, host.state().lastValue)
    }

    // 连续多事件终态：[9,18,27,12,21] 终窗最长段 3，得分 6000，lastValue 21。
    @Test
    fun `rp14 multi event final snapshot`() {
        val host = SlipMonotonicHost()
        for (raw in listOf(9, 18, 27, 12, 21)) {
            host.dispatch(SlipMonotonicEvent.Push(raw))
        }
        assertEquals(5, host.state().windowCount)
        assertEquals(3, host.state().runLen)
        assertEquals(6000, host.state().scoreMilli)
        assertEquals(21, host.state().lastValue)
    }
}
