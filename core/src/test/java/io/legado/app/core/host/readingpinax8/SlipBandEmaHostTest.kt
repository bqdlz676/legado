package io.legado.app.core.host.readingpinax8

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * readingpinax8 滑距束带状态机纯 JVM 单测。
 *
 * 判据回源 W621 §C：slips [0,36]、band [0,8]；
 * sampleMilli = round(10000.0*(0.7*slips/36.0 + 0.3*band/8.0))；
 * 整数 EMA N=4：首样本 ema=sample，之后 ema=(ema*3+sample)/4（Int 除法向下取整）；
 * trend 首样本 0，之后样本大于上一次为 1、小于为 -1、相等为 0；scoreMilli=emaMilli。
 * 断言按字段全等比对，改坏即红。
 */
class SlipBandEmaHostTest {

    // 空态：sample/ema/trend/score 全 0，事件总数 0，键序与快照声明一致。
    @Test
    fun `rp8 empty state zero and keys`() {
        val host = SlipBandEmaHost()
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("sampleMilli", "emaMilli", "trend", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 首样本初始化：ema 直接等于样本，trend 0，成功计数 1。
    @Test
    fun `rp8 first sample initializes ema equal sample`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Fit(36, 8))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 基准序列一：(36,8)→(18,4)→(9,2)→(27,6)，逐次命中 sample/ema/trend。
    @Test
    fun `rp8 baseline sequence four steps`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Fit(36, 8))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
        host.dispatch(SlipBandEmaEvent.Fit(18, 4))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(8750, host.snapshot()["emaMilli"])
        assertEquals(-1, host.snapshot()["trend"])
        host.dispatch(SlipBandEmaEvent.Fit(9, 2))
        assertEquals(2500, host.snapshot()["sampleMilli"])
        assertEquals(7187, host.snapshot()["emaMilli"])
        assertEquals(-1, host.snapshot()["trend"])
        host.dispatch(SlipBandEmaEvent.Fit(27, 6))
        assertEquals(7500, host.snapshot()["sampleMilli"])
        assertEquals(7265, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }

    // 基准序列二：(4,1)→(30,7)，1153/1153/0，8458/2979/1。
    @Test
    fun `rp8 baseline second sequence two steps`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Fit(4, 1))
        assertEquals(1153, host.snapshot()["sampleMilli"])
        assertEquals(1153, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
        host.dispatch(SlipBandEmaEvent.Fit(30, 7))
        assertEquals(8458, host.snapshot()["sampleMilli"])
        assertEquals(2979, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }

    // 连续上升：0 → 5000，trend 1，ema 为新样本的 1/4（1250）。
    @Test
    fun `rp8 consecutive rising trend one`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Fit(0, 0))
        host.dispatch(SlipBandEmaEvent.Fit(18, 4))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(1250, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }

    // 连续下降：10000 → 5000，trend -1，ema 8750。
    @Test
    fun `rp8 consecutive falling trend minus one`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Fit(36, 8))
        host.dispatch(SlipBandEmaEvent.Fit(18, 4))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(8750, host.snapshot()["emaMilli"])
        assertEquals(-1, host.snapshot()["trend"])
    }

    // 样本持平：同一字段再推一次，sample 相等，trend 0，ema 维持 3083。
    @Test
    fun `rp8 flat sample trend zero`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Fit(12, 2))
        host.dispatch(SlipBandEmaEvent.Fit(12, 2))
        assertEquals(3083, host.snapshot()["sampleMilli"])
        assertEquals(3083, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
    }

    // Reset 归位：清空 ema 与 prevSample，trend 回 0；之后再推样本视同首样本。
    @Test
    fun `rp8 reset clears ema prev and trend`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Fit(36, 8))
        host.dispatch(SlipBandEmaEvent.Fit(18, 4))
        host.dispatch(SlipBandEmaEvent.Reset)
        assertEquals(SlipBandEmaModel(0, 0, 0, 0), host.state())
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
        host.dispatch(SlipBandEmaEvent.Fit(18, 4))
        assertEquals(5000, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
    }

    // 钳制上界：空态 Widen(200) 距钳 36、Raise(200) 带钳 8，各计一次钳制。
    @Test
    fun `rp8 clamp upper bounds`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Widen(200))
        host.dispatch(SlipBandEmaEvent.Raise(200))
        assertEquals(36, host.state().slips)
        assertEquals(8, host.state().band)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(1, host.statsSnapshot()["bandClampCount"])
        assertEquals(10000, host.snapshot()["sampleMilli"])
    }

    // 钳制下界：满值后负增量把两字段都钳回 0。
    @Test
    fun `rp8 clamp lower bounds negative`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Fit(36, 8))
        host.dispatch(SlipBandEmaEvent.Widen(-200))
        host.dispatch(SlipBandEmaEvent.Raise(-200))
        assertEquals(0, host.state().slips)
        assertEquals(0, host.state().band)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // Fit 越界：999 钳到 36、-999 钳到 0，两字段各计钳制，样本按钳后值算。
    @Test
    fun `rp8 fit out of range clamps both fields`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Fit(999, -999))
        assertEquals(36, host.state().slips)
        assertEquals(0, host.state().band)
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(1, host.statsSnapshot()["bandClampCount"])
        assertEquals(7000, host.snapshot()["sampleMilli"])
    }

    // scoreMilli 恒等于 emaMilli。
    @Test
    fun `rp8 score milli equals ema milli`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Fit(18, 4))
        assertEquals(host.snapshot()["emaMilli"], host.snapshot()["scoreMilli"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // Widen 只改滑距：10/3 → 20/3，样本 5014，ema 3555，trend 1。
    @Test
    fun `rp8 widen adjusts slips only`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Fit(10, 3))
        host.dispatch(SlipBandEmaEvent.Widen(10))
        assertEquals(20, host.state().slips)
        assertEquals(3, host.state().band)
        assertEquals(5014, host.snapshot()["sampleMilli"])
        assertEquals(3555, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }

    // Raise 只改束带：10/3 → 10/6，样本 4194，ema 3350，trend 1。
    @Test
    fun `rp8 raise adjusts band only`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Fit(10, 3))
        host.dispatch(SlipBandEmaEvent.Raise(3))
        assertEquals(10, host.state().slips)
        assertEquals(6, host.state().band)
        assertEquals(4194, host.snapshot()["sampleMilli"])
        assertEquals(3350, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }

    // 空态 Reset 算幂等，不计成功。
    @Test
    fun `rp8 empty reset is idempotent`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 不变式：eventTotal == success + idempotent。
    @Test
    fun `rp8 invariant event total equals success idempotent`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Widen(0))
        host.dispatch(SlipBandEmaEvent.Fit(18, 4))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // 下跌保权：10000 → 0，ema 保留旧值 3/4，得 7500，trend -1。
    @Test
    fun `rp8 ema keeps previous three quarters on drop`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Fit(36, 8))
        host.dispatch(SlipBandEmaEvent.Fit(0, 0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(7500, host.snapshot()["emaMilli"])
        assertEquals(-1, host.snapshot()["trend"])
    }

    // 连续多事件终态：10/3 → Widen10 → Raise3 = 20/6，样本 3069→5014→6139，ema 3069→3555→4201。
    @Test
    fun `rp8 multi event final snapshot`() {
        val host = SlipBandEmaHost()
        host.dispatch(SlipBandEmaEvent.Fit(10, 3))
        host.dispatch(SlipBandEmaEvent.Widen(10))
        host.dispatch(SlipBandEmaEvent.Raise(3))
        assertEquals(20, host.state().slips)
        assertEquals(6, host.state().band)
        assertEquals(6139, host.snapshot()["sampleMilli"])
        assertEquals(4201, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }
}
