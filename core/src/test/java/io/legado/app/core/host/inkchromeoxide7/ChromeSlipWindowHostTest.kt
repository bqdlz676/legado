package io.legado.app.core.host.inkchromeoxide7

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkchromeoxide7 铬滑滑动窗口状态机纯 JVM 单测。
 *
 * 判据回源 W620 §B：chrome [0,10]、slip [0,6]；
 * sampleMilli = round(10000.0*(0.8*chrome/10.0 + 0.2*slip/6.0))；
 * 窗口保留最近 3 条，avgMilli 为窗口均值、peakMilli 为窗口最大值、windowCount 为条数。
 * 断言按字段全等比对，改坏即红。
 */
class ChromeSlipWindowHostTest {

    // 空态：样本/均值/峰值/条数全 0，键序 sampleMilli/avgMilli/peakMilli/windowCount/scoreMilli。
    @Test
    fun `ic7 empty state zeros and keys`() {
        val host = ChromeSlipWindowHost()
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

    // 基准序列一第 1 条：10/6 → 10000，窗口 1 条，均值峰值同为 10000。
    @Test
    fun `ic7 first sample one in window`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(10, 6))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["avgMilli"])
        assertEquals(10000, host.snapshot()["peakMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 基准序列一第 2 条：5/3 → 5000，窗口 2 条，均值 7500，峰值仍 10000。
    @Test
    fun `ic7 second sample two in window`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(10, 6))
        host.dispatch(ChromeSlipWindowEvent.Push(5, 3))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(7500, host.snapshot()["avgMilli"])
        assertEquals(10000, host.snapshot()["peakMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 基准序列一第 3 条：3/1 → 2733，窗口满 3 条，均值 5911，峰值 10000。
    @Test
    fun `ic7 third sample full window`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(10, 6))
        host.dispatch(ChromeSlipWindowEvent.Push(5, 3))
        host.dispatch(ChromeSlipWindowEvent.Push(3, 1))
        assertEquals(2733, host.snapshot()["sampleMilli"])
        assertEquals(5911, host.snapshot()["avgMilli"])
        assertEquals(10000, host.snapshot()["peakMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 基准序列一第 4 条：8/6 → 8400，挤掉最旧 10000，窗口 [5000,2733,8400]，均值 5378，峰值降到 8400。
    @Test
    fun `ic7 fourth sample evicts oldest peak drops`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(10, 6))
        host.dispatch(ChromeSlipWindowEvent.Push(5, 3))
        host.dispatch(ChromeSlipWindowEvent.Push(3, 1))
        host.dispatch(ChromeSlipWindowEvent.Push(8, 6))
        assertEquals(8400, host.snapshot()["sampleMilli"])
        assertEquals(5378, host.snapshot()["avgMilli"])
        assertEquals(8400, host.snapshot()["peakMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 基准序列二第 1 条：2/1 → 1933，窗口 1 条。
    @Test
    fun `ic7 second series first sample`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(2, 1))
        assertEquals(1933, host.snapshot()["sampleMilli"])
        assertEquals(1933, host.snapshot()["avgMilli"])
        assertEquals(1933, host.snapshot()["peakMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 基准序列二第 2 条：9/4 → 8533，窗口 2 条，均值 5233，峰值 8533。
    @Test
    fun `ic7 second series second sample`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(2, 1))
        host.dispatch(ChromeSlipWindowEvent.Push(9, 4))
        assertEquals(8533, host.snapshot()["sampleMilli"])
        assertEquals(5233, host.snapshot()["avgMilli"])
        assertEquals(8533, host.snapshot()["peakMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // Reset 复原：推入样本后 Reset，窗口清空，样本/均值/峰值/条数全部归 0。
    @Test
    fun `ic7 reset clears window to zero`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(10, 6))
        host.dispatch(ChromeSlipWindowEvent.Push(5, 3))
        host.dispatch(ChromeSlipWindowEvent.Reset)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["avgMilli"])
        assertEquals(0, host.snapshot()["peakMilli"])
        assertEquals(0, host.snapshot()["windowCount"])
        assertEquals(ChromeSlipWindowModel(), host.state())
    }

    // Reset 计数：Reset 事件记入 resetCount，eventTotal 同步累加。
    @Test
    fun `ic7 reset counts reset event`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(10, 6))
        host.dispatch(ChromeSlipWindowEvent.Reset)
        assertEquals(1, host.statsSnapshot()["resetCount"])
        assertEquals(2, host.statsSnapshot()["eventTotal"])
    }

    // 钳制上界：chrome 越上界钳到 10，计 chromeClampCount。
    @Test
    fun `ic7 clamp upper chrome`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(99, 3))
        assertEquals(10, host.state().chrome)
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
        assertEquals(0, host.statsSnapshot()["slipClampCount"])
    }

    // 钳制上界：slip 越上界钳到 6，计 slipClampCount。
    @Test
    fun `ic7 clamp upper slip`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(5, 99))
        assertEquals(6, host.state().slip)
        assertEquals(1, host.statsSnapshot()["slipClampCount"])
        assertEquals(0, host.statsSnapshot()["chromeClampCount"])
    }

    // 钳制下界：chrome 负值钳回 0。
    @Test
    fun `ic7 clamp lower chrome`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(-5, 3))
        assertEquals(0, host.state().chrome)
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
    }

    // 钳制下界：slip 负值钳回 0。
    @Test
    fun `ic7 clamp lower slip`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(5, -5))
        assertEquals(0, host.state().slip)
        assertEquals(1, host.statsSnapshot()["slipClampCount"])
    }

    // 钳制合计：两字段同时越界，clampedCount 计一次，分项各计一次。
    @Test
    fun `ic7 clamped count totals both fields`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(-99, 99))
        assertEquals(0, host.state().chrome)
        assertEquals(6, host.state().slip)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
        assertEquals(1, host.statsSnapshot()["slipClampCount"])
    }

    // scoreMilli 镜像当前样本：每次 Push 后 scoreMilli 与 sampleMilli 相等。
    @Test
    fun `ic7 score milli mirrors sample milli`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(8, 6))
        assertEquals(host.snapshot()["sampleMilli"], host.snapshot()["scoreMilli"])
        host.dispatch(ChromeSlipWindowEvent.Push(3, 1))
        assertEquals(host.snapshot()["sampleMilli"], host.snapshot()["scoreMilli"])
    }

    // 不变式：连续六次 Push，窗口条数始终不超过 3。
    @Test
    fun `ic7 window count never exceeds three`() {
        val host = ChromeSlipWindowHost()
        for (index in 0 until 6) {
            host.dispatch(ChromeSlipWindowEvent.Push(index, index))
            val count = host.snapshot()["windowCount"]!!
            assertEquals(true, count >= 1 && count <= 3)
        }
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 事件累计：eventTotal 等于 Push 次数加 Reset 次数。
    @Test
    fun `ic7 event total accumulates`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(10, 6))
        host.dispatch(ChromeSlipWindowEvent.Push(5, 3))
        host.dispatch(ChromeSlipWindowEvent.Reset)
        assertEquals(3, host.statsSnapshot()["eventTotal"])
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 峰值回落：先推入满值 10000，再连推三条零样本，高样本被挤出后峰值落到 0。
    @Test
    fun `ic7 peak falls after high evicted`() {
        val host = ChromeSlipWindowHost()
        host.dispatch(ChromeSlipWindowEvent.Push(10, 6))
        host.dispatch(ChromeSlipWindowEvent.Push(0, 0))
        host.dispatch(ChromeSlipWindowEvent.Push(0, 0))
        host.dispatch(ChromeSlipWindowEvent.Push(0, 0))
        assertEquals(0, host.snapshot()["peakMilli"])
        assertEquals(0, host.snapshot()["avgMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }
}
