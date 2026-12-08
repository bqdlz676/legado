package io.legado.app.core.host.shelfabacus10

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * shelfabacus10 珠隙滑动窗口状态机纯 JVM 单测。
 *
 * 判据回源 W620 §A：bead [0,24]、gap [0,10]；
 * sampleMilli = round(10000.0*(0.7*bead/24.0 + 0.3*gap/10.0))；
 * 窗口保留最近 3 条，avgMilli 为窗口均值、peakMilli 为窗口最大值、windowCount 为条数。
 * 断言按字段全等比对，改坏即红。
 */
class BeadGapWindowHostTest {

    // 空态：样本/均值/峰值/条数全 0，键序 sampleMilli/avgMilli/peakMilli/windowCount/scoreMilli。
    @Test
    fun `ab10 empty state zeros and keys`() {
        val host = BeadGapWindowHost()
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["avgMilli"])
        assertEquals(0, host.snapshot()["peakMilli"])
        assertEquals(0, host.snapshot()["windowCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(
            listOf("sampleMilli", "avgMilli", "peakMilli", "windowCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 基准序列一第 1 条：24/10 → 10000，窗口 1 条，均值峰值同为 10000。
    @Test
    fun `ab10 first sample one in window`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(24, 10))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["avgMilli"])
        assertEquals(10000, host.snapshot()["peakMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 基准序列一第 2 条：12/5 → 5000，窗口 2 条，均值 7500，峰值仍 10000。
    @Test
    fun `ab10 second sample two in window`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(24, 10))
        host.dispatch(BeadGapWindowEvent.Push(12, 5))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(7500, host.snapshot()["avgMilli"])
        assertEquals(10000, host.snapshot()["peakMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 基准序列一第 3 条：0/0 → 0，窗口满 3 条，均值 5000，峰值 10000。
    @Test
    fun `ab10 third sample full window`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(24, 10))
        host.dispatch(BeadGapWindowEvent.Push(12, 5))
        host.dispatch(BeadGapWindowEvent.Push(0, 0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(5000, host.snapshot()["avgMilli"])
        assertEquals(10000, host.snapshot()["peakMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 基准序列一第 4 条：18/8 → 7650，挤掉最旧 10000，窗口 [5000,0,7650]，均值 4217，峰值降到 7650。
    @Test
    fun `ab10 fourth sample evicts oldest peak drops`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(24, 10))
        host.dispatch(BeadGapWindowEvent.Push(12, 5))
        host.dispatch(BeadGapWindowEvent.Push(0, 0))
        host.dispatch(BeadGapWindowEvent.Push(18, 8))
        assertEquals(7650, host.snapshot()["sampleMilli"])
        assertEquals(4217, host.snapshot()["avgMilli"])
        assertEquals(7650, host.snapshot()["peakMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 基准序列二第 1 条：6/2 → 2350，窗口 1 条。
    @Test
    fun `ab10 second series first sample`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(6, 2))
        assertEquals(2350, host.snapshot()["sampleMilli"])
        assertEquals(2350, host.snapshot()["avgMilli"])
        assertEquals(2350, host.snapshot()["peakMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 基准序列二第 2 条：12/4 → 4700，窗口 2 条，均值 3525，峰值 4700。
    @Test
    fun `ab10 second series second sample`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(6, 2))
        host.dispatch(BeadGapWindowEvent.Push(12, 4))
        assertEquals(4700, host.snapshot()["sampleMilli"])
        assertEquals(3525, host.snapshot()["avgMilli"])
        assertEquals(4700, host.snapshot()["peakMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // Reset 复原：推入样本后 Reset，窗口清空，样本/均值/峰值/条数全部归 0。
    @Test
    fun `ab10 reset clears window to zero`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(24, 10))
        host.dispatch(BeadGapWindowEvent.Push(12, 5))
        host.dispatch(BeadGapWindowEvent.Reset)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["avgMilli"])
        assertEquals(0, host.snapshot()["peakMilli"])
        assertEquals(0, host.snapshot()["windowCount"])
        assertEquals(BeadGapWindowModel(), host.state())
    }

    // Reset 计数：Reset 事件记入 resetCount，eventTotal 同步累加。
    @Test
    fun `ab10 reset counts reset event`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(24, 10))
        host.dispatch(BeadGapWindowEvent.Reset)
        assertEquals(1, host.statsSnapshot()["resetCount"])
        assertEquals(2, host.statsSnapshot()["eventTotal"])
    }

    // 钳制上界：bead 越上界钳到 24，计 beadClampCount。
    @Test
    fun `ab10 clamp upper bead`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(99, 5))
        assertEquals(24, host.state().bead)
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
        assertEquals(0, host.statsSnapshot()["gapClampCount"])
    }

    // 钳制上界：gap 越上界钳到 10，计 gapClampCount。
    @Test
    fun `ab10 clamp upper gap`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(12, 99))
        assertEquals(10, host.state().gap)
        assertEquals(1, host.statsSnapshot()["gapClampCount"])
        assertEquals(0, host.statsSnapshot()["beadClampCount"])
    }

    // 钳制下界：bead 负值钳回 0。
    @Test
    fun `ab10 clamp lower bead`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(-5, 5))
        assertEquals(0, host.state().bead)
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
    }

    // 钳制下界：gap 负值钳回 0。
    @Test
    fun `ab10 clamp lower gap`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(12, -5))
        assertEquals(0, host.state().gap)
        assertEquals(1, host.statsSnapshot()["gapClampCount"])
    }

    // 钳制合计：两字段同时越界，clampedCount 计一次，分项各计一次。
    @Test
    fun `ab10 clamped count totals both fields`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(-99, 99))
        assertEquals(0, host.state().bead)
        assertEquals(10, host.state().gap)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
        assertEquals(1, host.statsSnapshot()["gapClampCount"])
    }

    // scoreMilli 镜像当前样本：每次 Push 后 scoreMilli 与 sampleMilli 相等。
    @Test
    fun `ab10 score milli mirrors sample milli`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(18, 8))
        assertEquals(host.snapshot()["sampleMilli"], host.snapshot()["scoreMilli"])
        host.dispatch(BeadGapWindowEvent.Push(0, 0))
        assertEquals(host.snapshot()["sampleMilli"], host.snapshot()["scoreMilli"])
    }

    // 不变式：连续六次 Push，窗口条数始终不超过 3。
    @Test
    fun `ab10 window count never exceeds three`() {
        val host = BeadGapWindowHost()
        for (index in 0 until 6) {
            host.dispatch(BeadGapWindowEvent.Push(index, index))
            val count = host.snapshot()["windowCount"]!!
            assertEquals(true, count >= 1 && count <= 3)
        }
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 事件累计：eventTotal 等于 Push 次数加 Reset 次数。
    @Test
    fun `ab10 event total accumulates`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(24, 10))
        host.dispatch(BeadGapWindowEvent.Push(12, 5))
        host.dispatch(BeadGapWindowEvent.Reset)
        assertEquals(3, host.statsSnapshot()["eventTotal"])
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 峰值回落：先推入满值 10000，再连推三条零样本，高样本被挤出后峰值落到 0。
    @Test
    fun `ab10 peak falls after high evicted`() {
        val host = BeadGapWindowHost()
        host.dispatch(BeadGapWindowEvent.Push(24, 10))
        host.dispatch(BeadGapWindowEvent.Push(0, 0))
        host.dispatch(BeadGapWindowEvent.Push(0, 0))
        host.dispatch(BeadGapWindowEvent.Push(0, 0))
        assertEquals(0, host.snapshot()["peakMilli"])
        assertEquals(0, host.snapshot()["avgMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }
}
