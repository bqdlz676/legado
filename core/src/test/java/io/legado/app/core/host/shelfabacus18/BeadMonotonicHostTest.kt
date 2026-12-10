package io.legado.app.core.host.shelfabacus18

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * shelfabacus18 算珠单调段状态机纯 JVM 单测。
 *
 * 判据回源 W633：bead [0,24]；窗口上限 5，每步扫窗口求最长严格递增连续段 runLen，
 * scoreMilli = runLen * 2000；Reset 清窗口；越界钳制后入窗。
 * 断言按字段全等比对，改坏即红。
 */
class BeadMonotonicHostTest {

    // 空态：lastValue 0、runLen 1、windowCount 0、scoreMilli 2000，事件总数 0，键序固定。
    @Test
    fun `ab18 empty state baseline and keys`() {
        val host = BeadMonotonicHost()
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
    fun `ab18 single sample runLen one`() {
        val host = BeadMonotonicHost()
        host.dispatch(BeadMonotonicEvent.Push(4))
        assertEquals(4, host.state().lastValue)
        assertEquals(1, host.state().runLen)
        assertEquals(1, host.state().windowCount)
        assertEquals(2000, host.state().scoreMilli)
    }

    // 两次递增：4<8，runLen 2，得分 4000。
    @Test
    fun `ab18 two rising runLen two`() {
        val host = BeadMonotonicHost()
        host.dispatch(BeadMonotonicEvent.Push(4))
        host.dispatch(BeadMonotonicEvent.Push(8))
        assertEquals(8, host.state().lastValue)
        assertEquals(2, host.state().runLen)
        assertEquals(2, host.state().windowCount)
        assertEquals(4000, host.state().scoreMilli)
    }

    // 三次递增：4<8<12，runLen 3，得分 6000。
    @Test
    fun `ab18 three rising runLen three`() {
        val host = BeadMonotonicHost()
        host.dispatch(BeadMonotonicEvent.Push(4))
        host.dispatch(BeadMonotonicEvent.Push(8))
        host.dispatch(BeadMonotonicEvent.Push(12))
        assertEquals(12, host.state().lastValue)
        assertEquals(3, host.state().runLen)
        assertEquals(3, host.state().windowCount)
        assertEquals(6000, host.state().scoreMilli)
    }

    // 权威基准 [4,8,12,6,14,20]：逐步命中 (runLen, scoreMilli, windowCount)。
    @Test
    fun `ab18 baseline sequence per step`() {
        val host = BeadMonotonicHost()
        val sequence = listOf(4, 8, 12, 6, 14, 20)
        val expected = listOf(
            Triple(1, 2000, 1),
            Triple(2, 4000, 2),
            Triple(3, 6000, 3),
            Triple(3, 6000, 4),
            Triple(3, 6000, 5),
            Triple(3, 6000, 5),
        )
        for ((raw, expect) in sequence.zip(expected)) {
            host.dispatch(BeadMonotonicEvent.Push(raw))
            assertEquals(expect.first, host.snapshot()["runLen"])
            assertEquals(expect.second, host.snapshot()["scoreMilli"])
            assertEquals(expect.third, host.snapshot()["windowCount"])
        }
        assertEquals(20, host.state().lastValue)
    }

    // 回落段：10>3 不构成递增，runLen 回到 1，得分 2000。
    @Test
    fun `ab18 fall back runLen one`() {
        val host = BeadMonotonicHost()
        host.dispatch(BeadMonotonicEvent.Push(10))
        host.dispatch(BeadMonotonicEvent.Push(3))
        assertEquals(3, host.state().lastValue)
        assertEquals(1, host.state().runLen)
        assertEquals(2, host.state().windowCount)
        assertEquals(2000, host.state().scoreMilli)
    }

    // 窗口上限：第六条入窗后样本数仍为 5，最旧样本被挤出。
    @Test
    fun `ab18 window caps at five`() {
        val host = BeadMonotonicHost()
        for (raw in listOf(1, 2, 3, 4, 5)) {
            host.dispatch(BeadMonotonicEvent.Push(raw))
        }
        assertEquals(5, host.state().windowCount)
        host.dispatch(BeadMonotonicEvent.Push(6))
        assertEquals(5, host.state().windowCount)
        assertEquals(6, host.state().lastValue)
    }

    // runLen 受窗口长度约束：五连增 runLen 5、得分 10000；第六条滑窗后仍是五连增。
    @Test
    fun `ab18 runLen bounded by window five`() {
        val host = BeadMonotonicHost()
        for (raw in listOf(1, 2, 3, 4, 5)) {
            host.dispatch(BeadMonotonicEvent.Push(raw))
        }
        assertEquals(5, host.state().runLen)
        assertEquals(10000, host.state().scoreMilli)
        host.dispatch(BeadMonotonicEvent.Push(6))
        assertEquals(5, host.state().runLen)
        assertEquals(10000, host.state().scoreMilli)
    }

    // 钳制上界：100 钳到 24，beadClampCount +1，入窗的是钳制后的值。
    @Test
    fun `ab18 clamp upper bound`() {
        val host = BeadMonotonicHost()
        host.dispatch(BeadMonotonicEvent.Push(100))
        assertEquals(24, host.state().lastValue)
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
        assertEquals(1, host.state().windowCount)
    }

    // 钳制下界：-5 钳到 0，beadClampCount +1。
    @Test
    fun `ab18 clamp lower bound`() {
        val host = BeadMonotonicHost()
        host.dispatch(BeadMonotonicEvent.Push(-5))
        assertEquals(0, host.state().lastValue)
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
        assertEquals(1, host.state().windowCount)
    }

    // 钳制后的值参与递增：-10 钳 0，再 1/2/3/4 入窗成五连增，runLen 5、得分 10000。
    @Test
    fun `ab18 clamped value enters window`() {
        val host = BeadMonotonicHost()
        for (raw in listOf(-10, 1, 2, 3, 4)) {
            host.dispatch(BeadMonotonicEvent.Push(raw))
        }
        assertEquals(4, host.state().lastValue)
        assertEquals(5, host.state().runLen)
        assertEquals(5, host.state().windowCount)
        assertEquals(10000, host.state().scoreMilli)
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
    }

    // 等值不算严格递增：5,5 第二段不增长，runLen 1。
    @Test
    fun `ab18 equal values not strict`() {
        val host = BeadMonotonicHost()
        host.dispatch(BeadMonotonicEvent.Push(5))
        host.dispatch(BeadMonotonicEvent.Push(5))
        assertEquals(1, host.state().runLen)
        assertEquals(2, host.state().windowCount)
        assertEquals(2000, host.state().scoreMilli)
    }

    // Reset 清窗口：清完回到空态，windowCount 0、runLen 1、得分 2000、lastValue 0。
    @Test
    fun `ab18 reset clears window`() {
        val host = BeadMonotonicHost()
        for (raw in listOf(4, 8, 12)) {
            host.dispatch(BeadMonotonicEvent.Push(raw))
        }
        host.dispatch(BeadMonotonicEvent.Reset)
        assertEquals(0, host.state().windowCount)
        assertEquals(1, host.state().runLen)
        assertEquals(2000, host.state().scoreMilli)
        assertEquals(0, host.state().lastValue)
    }

    // 空态 Reset 算幂等：idempotent +1，success 不加。
    @Test
    fun `ab18 reset on empty idempotent`() {
        val host = BeadMonotonicHost()
        host.dispatch(BeadMonotonicEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // Reset 后重新推入：窗口已清空，新样本单独成段，runLen 1。
    @Test
    fun `ab18 reset then push fresh`() {
        val host = BeadMonotonicHost()
        for (raw in listOf(4, 8, 12)) {
            host.dispatch(BeadMonotonicEvent.Push(raw))
        }
        host.dispatch(BeadMonotonicEvent.Reset)
        host.dispatch(BeadMonotonicEvent.Push(7))
        assertEquals(1, host.state().windowCount)
        assertEquals(1, host.state().runLen)
        assertEquals(2000, host.state().scoreMilli)
        assertEquals(7, host.state().lastValue)
    }

    // 不变式：eventTotal == success + idempotent（本状态机无拒绝路径）。
    @Test
    fun `ab18 invariant event total equals breakdown`() {
        val host = BeadMonotonicHost()
        host.dispatch(BeadMonotonicEvent.Push(4))
        host.dispatch(BeadMonotonicEvent.Push(8))
        host.dispatch(BeadMonotonicEvent.Reset)
        host.dispatch(BeadMonotonicEvent.Push(-1))
        host.dispatch(BeadMonotonicEvent.Push(3))
        val snapshot = host.statsSnapshot()
        assertEquals(
            snapshot["eventTotal"],
            snapshot["successCount"]!! + snapshot["idempotentCount"]!!,
        )
    }

    // 滑窗挤出最旧：[1,2,3,4,5,0] 终窗 [2,3,4,5,0]，最长递增段 4，得分 8000。
    @Test
    fun `ab18 sliding drop oldest`() {
        val host = BeadMonotonicHost()
        for (raw in listOf(1, 2, 3, 4, 5, 0)) {
            host.dispatch(BeadMonotonicEvent.Push(raw))
        }
        assertEquals(5, host.state().windowCount)
        assertEquals(4, host.state().runLen)
        assertEquals(8000, host.state().scoreMilli)
        assertEquals(0, host.state().lastValue)
    }

    // 连续多事件终态：[3,7,11,5,9] 终窗最长段 3，得分 6000，lastValue 9。
    @Test
    fun `ab18 multi event final snapshot`() {
        val host = BeadMonotonicHost()
        for (raw in listOf(3, 7, 11, 5, 9)) {
            host.dispatch(BeadMonotonicEvent.Push(raw))
        }
        assertEquals(5, host.state().windowCount)
        assertEquals(3, host.state().runLen)
        assertEquals(6000, host.state().scoreMilli)
        assertEquals(9, host.state().lastValue)
    }
}
