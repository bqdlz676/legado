package io.legado.app.core.host.readingpinax7

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * readingpinax7 簿缘滑动窗口状态机纯 JVM 单测。
 *
 * 判据回源 W620 §C：slips [0,36]、margin [0,14]；
 * sampleMilli = round(10000.0*(0.65*slips/36.0 + 0.35*margin/14.0))；
 * 窗口保留最近 3 条，avgMilli 为窗口均值、peakMilli 为窗口最大值、windowCount 为条数。
 * 断言按字段全等比对，改坏即红。
 */
class SlipMarginWindowHostTest {

    // 空态：样本/均值/峰值/条数全 0，键序 sampleMilli/avgMilli/peakMilli/windowCount/scoreMilli。
    @Test
    fun `rp7 empty state zeros and keys`() {
        val host = SlipMarginWindowHost()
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

    // 基准序列一第 1 条：36/14 → 10000，窗口 1 条，均值峰值同为 10000。
    @Test
    fun `rp7 first sample one in window`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(36, 14))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["avgMilli"])
        assertEquals(10000, host.snapshot()["peakMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 基准序列一第 2 条：18/7 → 5000，窗口 2 条，均值 7500，峰值仍 10000。
    @Test
    fun `rp7 second sample two in window`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(36, 14))
        host.dispatch(SlipMarginWindowEvent.Push(18, 7))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(7500, host.snapshot()["avgMilli"])
        assertEquals(10000, host.snapshot()["peakMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // 基准序列一第 3 条：9/3 → 2375，窗口满 3 条，均值 5792，峰值 10000。
    @Test
    fun `rp7 third sample full window`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(36, 14))
        host.dispatch(SlipMarginWindowEvent.Push(18, 7))
        host.dispatch(SlipMarginWindowEvent.Push(9, 3))
        assertEquals(2375, host.snapshot()["sampleMilli"])
        assertEquals(5792, host.snapshot()["avgMilli"])
        assertEquals(10000, host.snapshot()["peakMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 基准序列一第 4 条：27/11 → 7625，挤掉最旧 10000，窗口 [5000,2375,7625]，均值 5000，峰值降到 7625。
    @Test
    fun `rp7 fourth sample evicts oldest peak drops`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(36, 14))
        host.dispatch(SlipMarginWindowEvent.Push(18, 7))
        host.dispatch(SlipMarginWindowEvent.Push(9, 3))
        host.dispatch(SlipMarginWindowEvent.Push(27, 11))
        assertEquals(7625, host.snapshot()["sampleMilli"])
        assertEquals(5000, host.snapshot()["avgMilli"])
        assertEquals(7625, host.snapshot()["peakMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 基准序列二第 1 条：4/1 → 972，窗口 1 条。
    @Test
    fun `rp7 second series first sample`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(4, 1))
        assertEquals(972, host.snapshot()["sampleMilli"])
        assertEquals(972, host.snapshot()["avgMilli"])
        assertEquals(972, host.snapshot()["peakMilli"])
        assertEquals(1, host.snapshot()["windowCount"])
    }

    // 基准序列二第 2 条：30/12 → 8417，窗口 2 条，均值 4694，峰值 8417。
    @Test
    fun `rp7 second series second sample`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(4, 1))
        host.dispatch(SlipMarginWindowEvent.Push(30, 12))
        assertEquals(8417, host.snapshot()["sampleMilli"])
        assertEquals(4694, host.snapshot()["avgMilli"])
        assertEquals(8417, host.snapshot()["peakMilli"])
        assertEquals(2, host.snapshot()["windowCount"])
    }

    // Reset 复原：推入样本后 Reset，窗口清空，样本/均值/峰值/条数全部归 0。
    @Test
    fun `rp7 reset clears window to zero`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(36, 14))
        host.dispatch(SlipMarginWindowEvent.Push(18, 7))
        host.dispatch(SlipMarginWindowEvent.Reset)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["avgMilli"])
        assertEquals(0, host.snapshot()["peakMilli"])
        assertEquals(0, host.snapshot()["windowCount"])
        assertEquals(SlipMarginWindowModel(), host.state())
    }

    // Reset 计数：Reset 事件记入 resetCount，eventTotal 同步累加。
    @Test
    fun `rp7 reset counts reset event`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(36, 14))
        host.dispatch(SlipMarginWindowEvent.Reset)
        assertEquals(1, host.statsSnapshot()["resetCount"])
        assertEquals(2, host.statsSnapshot()["eventTotal"])
    }

    // 钳制上界：slips 越上界钳到 36，计 slipsClampCount。
    @Test
    fun `rp7 clamp upper slips`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(99, 7))
        assertEquals(36, host.state().slips)
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(0, host.statsSnapshot()["marginClampCount"])
    }

    // 钳制上界：margin 越上界钳到 14，计 marginClampCount。
    @Test
    fun `rp7 clamp upper margin`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(18, 99))
        assertEquals(14, host.state().margin)
        assertEquals(1, host.statsSnapshot()["marginClampCount"])
        assertEquals(0, host.statsSnapshot()["slipsClampCount"])
    }

    // 钳制下界：slips 负值钳回 0。
    @Test
    fun `rp7 clamp lower slips`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(-5, 7))
        assertEquals(0, host.state().slips)
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
    }

    // 钳制下界：margin 负值钳回 0。
    @Test
    fun `rp7 clamp lower margin`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(18, -5))
        assertEquals(0, host.state().margin)
        assertEquals(1, host.statsSnapshot()["marginClampCount"])
    }

    // 钳制合计：两字段同时越界，clampedCount 计一次，分项各计一次。
    @Test
    fun `rp7 clamped count totals both fields`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(-99, 99))
        assertEquals(0, host.state().slips)
        assertEquals(14, host.state().margin)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(1, host.statsSnapshot()["marginClampCount"])
    }

    // scoreMilli 镜像当前样本：每次 Push 后 scoreMilli 与 sampleMilli 相等。
    @Test
    fun `rp7 score milli mirrors sample milli`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(27, 11))
        assertEquals(host.snapshot()["sampleMilli"], host.snapshot()["scoreMilli"])
        host.dispatch(SlipMarginWindowEvent.Push(9, 3))
        assertEquals(host.snapshot()["sampleMilli"], host.snapshot()["scoreMilli"])
    }

    // 不变式：连续六次 Push，窗口条数始终不超过 3。
    @Test
    fun `rp7 window count never exceeds three`() {
        val host = SlipMarginWindowHost()
        for (index in 0 until 6) {
            host.dispatch(SlipMarginWindowEvent.Push(index, index))
            val count = host.snapshot()["windowCount"]!!
            assertEquals(true, count >= 1 && count <= 3)
        }
        assertEquals(3, host.snapshot()["windowCount"])
    }

    // 事件累计：eventTotal 等于 Push 次数加 Reset 次数。
    @Test
    fun `rp7 event total accumulates`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(36, 14))
        host.dispatch(SlipMarginWindowEvent.Push(18, 7))
        host.dispatch(SlipMarginWindowEvent.Reset)
        assertEquals(3, host.statsSnapshot()["eventTotal"])
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 峰值回落：先推入满值 10000，再连推三条零样本，高样本被挤出后峰值落到 0。
    @Test
    fun `rp7 peak falls after high evicted`() {
        val host = SlipMarginWindowHost()
        host.dispatch(SlipMarginWindowEvent.Push(36, 14))
        host.dispatch(SlipMarginWindowEvent.Push(0, 0))
        host.dispatch(SlipMarginWindowEvent.Push(0, 0))
        host.dispatch(SlipMarginWindowEvent.Push(0, 0))
        assertEquals(0, host.snapshot()["peakMilli"])
        assertEquals(0, host.snapshot()["avgMilli"])
        assertEquals(3, host.snapshot()["windowCount"])
    }
}
