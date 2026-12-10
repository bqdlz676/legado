package io.legado.app.core.host.inkchromeoxide14

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkchromeoxide14 铬墨单调段状态机纯 JVM 单测。
 *
 * 判据回源 W633：chalk [0,9]；窗口上限 5，每步扫窗口求最长严格递增连续段 runLen，
 * scoreMilli = runLen * 2000；Reset 清窗口；越界钳制后入窗。
 * 断言按字段全等比对，改坏即红。
 */
class ChromeMonotonicHostTest {

    // 空态：lastValue 0、runLen 1、windowCount 0、scoreMilli 2000，事件总数 0，键序固定。
    @Test
    fun `co14 empty state baseline and keys`() {
        val host = ChromeMonotonicHost()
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
    fun `co14 single sample runLen one`() {
        val host = ChromeMonotonicHost()
        host.dispatch(ChromeMonotonicEvent.Push(2))
        assertEquals(2, host.state().lastValue)
        assertEquals(1, host.state().runLen)
        assertEquals(1, host.state().windowCount)
        assertEquals(2000, host.state().scoreMilli)
    }

    // 两次递增：2<4，runLen 2，得分 4000。
    @Test
    fun `co14 two rising runLen two`() {
        val host = ChromeMonotonicHost()
        host.dispatch(ChromeMonotonicEvent.Push(2))
        host.dispatch(ChromeMonotonicEvent.Push(4))
        assertEquals(4, host.state().lastValue)
        assertEquals(2, host.state().runLen)
        assertEquals(2, host.state().windowCount)
        assertEquals(4000, host.state().scoreMilli)
    }

    // 三次递增：2<4<6，runLen 3，得分 6000。
    @Test
    fun `co14 three rising runLen three`() {
        val host = ChromeMonotonicHost()
        host.dispatch(ChromeMonotonicEvent.Push(2))
        host.dispatch(ChromeMonotonicEvent.Push(4))
        host.dispatch(ChromeMonotonicEvent.Push(6))
        assertEquals(6, host.state().lastValue)
        assertEquals(3, host.state().runLen)
        assertEquals(3, host.state().windowCount)
        assertEquals(6000, host.state().scoreMilli)
    }

    // 权威基准 [2,4,6,3,7,9]：逐步命中 (runLen, scoreMilli, windowCount)。
    @Test
    fun `co14 baseline sequence per step`() {
        val host = ChromeMonotonicHost()
        val sequence = listOf(2, 4, 6, 3, 7, 9)
        val expected = listOf(
            Triple(1, 2000, 1),
            Triple(2, 4000, 2),
            Triple(3, 6000, 3),
            Triple(3, 6000, 4),
            Triple(3, 6000, 5),
            Triple(3, 6000, 5),
        )
        for ((raw, expect) in sequence.zip(expected)) {
            host.dispatch(ChromeMonotonicEvent.Push(raw))
            assertEquals(expect.first, host.snapshot()["runLen"])
            assertEquals(expect.second, host.snapshot()["scoreMilli"])
            assertEquals(expect.third, host.snapshot()["windowCount"])
        }
        assertEquals(9, host.state().lastValue)
    }

    // 回落段：8>2 不构成递增，runLen 回到 1，得分 2000。
    @Test
    fun `co14 fall back runLen one`() {
        val host = ChromeMonotonicHost()
        host.dispatch(ChromeMonotonicEvent.Push(8))
        host.dispatch(ChromeMonotonicEvent.Push(2))
        assertEquals(2, host.state().lastValue)
        assertEquals(1, host.state().runLen)
        assertEquals(2, host.state().windowCount)
        assertEquals(2000, host.state().scoreMilli)
    }

    // 窗口上限：第六条入窗后样本数仍为 5，最旧样本被挤出。
    @Test
    fun `co14 window caps at five`() {
        val host = ChromeMonotonicHost()
        for (raw in listOf(1, 2, 3, 4, 5)) {
            host.dispatch(ChromeMonotonicEvent.Push(raw))
        }
        assertEquals(5, host.state().windowCount)
        host.dispatch(ChromeMonotonicEvent.Push(6))
        assertEquals(5, host.state().windowCount)
        assertEquals(6, host.state().lastValue)
    }

    // runLen 受窗口长度约束：五连增 runLen 5、得分 10000；第六条滑窗后回落为 4。
    @Test
    fun `co14 runLen bounded by window five`() {
        val host = ChromeMonotonicHost()
        for (raw in listOf(1, 3, 5, 7, 9)) {
            host.dispatch(ChromeMonotonicEvent.Push(raw))
        }
        assertEquals(5, host.state().runLen)
        assertEquals(10000, host.state().scoreMilli)
        host.dispatch(ChromeMonotonicEvent.Push(2))
        assertEquals(4, host.state().runLen)
        assertEquals(8000, host.state().scoreMilli)
    }

    // 钳制上界：100 钳到 9，chalkClampCount +1，入窗的是钳制后的值。
    @Test
    fun `co14 clamp upper bound`() {
        val host = ChromeMonotonicHost()
        host.dispatch(ChromeMonotonicEvent.Push(100))
        assertEquals(9, host.state().lastValue)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertEquals(1, host.state().windowCount)
    }

    // 钳制下界：-5 钳到 0，chalkClampCount +1。
    @Test
    fun `co14 clamp lower bound`() {
        val host = ChromeMonotonicHost()
        host.dispatch(ChromeMonotonicEvent.Push(-5))
        assertEquals(0, host.state().lastValue)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertEquals(1, host.state().windowCount)
    }

    // 钳制后的值参与递增：-1 钳 0，再 1/2/3/4 入窗成五连增，runLen 5、得分 10000。
    @Test
    fun `co14 clamped value enters window`() {
        val host = ChromeMonotonicHost()
        for (raw in listOf(-1, 1, 2, 3, 4)) {
            host.dispatch(ChromeMonotonicEvent.Push(raw))
        }
        assertEquals(4, host.state().lastValue)
        assertEquals(5, host.state().runLen)
        assertEquals(5, host.state().windowCount)
        assertEquals(10000, host.state().scoreMilli)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
    }

    // 等值不算严格递增：4,4 第二段不增长，runLen 1。
    @Test
    fun `co14 equal values not strict`() {
        val host = ChromeMonotonicHost()
        host.dispatch(ChromeMonotonicEvent.Push(4))
        host.dispatch(ChromeMonotonicEvent.Push(4))
        assertEquals(1, host.state().runLen)
        assertEquals(2, host.state().windowCount)
        assertEquals(2000, host.state().scoreMilli)
    }

    // Reset 清窗口：清完回到空态，windowCount 0、runLen 1、得分 2000、lastValue 0。
    @Test
    fun `co14 reset clears window`() {
        val host = ChromeMonotonicHost()
        for (raw in listOf(2, 4, 6)) {
            host.dispatch(ChromeMonotonicEvent.Push(raw))
        }
        host.dispatch(ChromeMonotonicEvent.Reset)
        assertEquals(0, host.state().windowCount)
        assertEquals(1, host.state().runLen)
        assertEquals(2000, host.state().scoreMilli)
        assertEquals(0, host.state().lastValue)
    }

    // 空态 Reset 算幂等：idempotent +1，success 不加。
    @Test
    fun `co14 reset on empty idempotent`() {
        val host = ChromeMonotonicHost()
        host.dispatch(ChromeMonotonicEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // Reset 后重新推入：窗口已清空，新样本单独成段，runLen 1。
    @Test
    fun `co14 reset then push fresh`() {
        val host = ChromeMonotonicHost()
        for (raw in listOf(2, 4, 6)) {
            host.dispatch(ChromeMonotonicEvent.Push(raw))
        }
        host.dispatch(ChromeMonotonicEvent.Reset)
        host.dispatch(ChromeMonotonicEvent.Push(5))
        assertEquals(1, host.state().windowCount)
        assertEquals(1, host.state().runLen)
        assertEquals(2000, host.state().scoreMilli)
        assertEquals(5, host.state().lastValue)
    }

    // 不变式：eventTotal == success + idempotent（本状态机无拒绝路径）。
    @Test
    fun `co14 invariant event total equals breakdown`() {
        val host = ChromeMonotonicHost()
        host.dispatch(ChromeMonotonicEvent.Push(2))
        host.dispatch(ChromeMonotonicEvent.Push(4))
        host.dispatch(ChromeMonotonicEvent.Reset)
        host.dispatch(ChromeMonotonicEvent.Push(-1))
        host.dispatch(ChromeMonotonicEvent.Push(3))
        val snapshot = host.statsSnapshot()
        assertEquals(
            snapshot["eventTotal"],
            snapshot["successCount"]!! + snapshot["idempotentCount"]!!,
        )
    }

    // 滑窗挤出最旧：[1,2,3,4,5,0] 终窗 [2,3,4,5,0]，最长递增段 4，得分 8000。
    @Test
    fun `co14 sliding drop oldest`() {
        val host = ChromeMonotonicHost()
        for (raw in listOf(1, 2, 3, 4, 5, 0)) {
            host.dispatch(ChromeMonotonicEvent.Push(raw))
        }
        assertEquals(5, host.state().windowCount)
        assertEquals(4, host.state().runLen)
        assertEquals(8000, host.state().scoreMilli)
        assertEquals(0, host.state().lastValue)
    }

    // 连续多事件终态：[2,5,8,3,6] 终窗最长段 3，得分 6000，lastValue 6。
    @Test
    fun `co14 multi event final snapshot`() {
        val host = ChromeMonotonicHost()
        for (raw in listOf(2, 5, 8, 3, 6)) {
            host.dispatch(ChromeMonotonicEvent.Push(raw))
        }
        assertEquals(5, host.state().windowCount)
        assertEquals(3, host.state().runLen)
        assertEquals(6000, host.state().scoreMilli)
        assertEquals(6, host.state().lastValue)
    }
}
