package io.legado.app.core.host.inkchromeoxide8

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkchromeoxide8 铬灰洗涤状态机纯 JVM 单测。
 *
 * 判据回源 W621 §B：chrome [0,10]、wash [0,4]；
 * sampleMilli = round(10000.0*(0.75*chrome/10.0 + 0.25*wash/4.0))；
 * 整数 EMA N=4：首样本 ema=sample，之后 ema=(ema*3+sample)/4（Int 除法向下取整）；
 * trend 首样本 0，之后样本大于上一次为 1、小于为 -1、相等为 0；scoreMilli=emaMilli。
 * 断言按字段全等比对，改坏即红。
 */
class ChromeWashEmaHostTest {

    // 空态：sample/ema/trend/score 全 0，事件总数 0，键序与快照声明一致。
    @Test
    fun `ic8 empty state zero and keys`() {
        val host = ChromeWashEmaHost()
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
    fun `ic8 first sample initializes ema equal sample`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Fit(10, 4))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 基准序列一：(10,4)→(5,2)→(2,1)→(8,3)，逐次命中 sample/ema/trend。
    @Test
    fun `ic8 baseline sequence four steps`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Fit(10, 4))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
        host.dispatch(ChromeWashEmaEvent.Fit(5, 2))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(8750, host.snapshot()["emaMilli"])
        assertEquals(-1, host.snapshot()["trend"])
        host.dispatch(ChromeWashEmaEvent.Fit(2, 1))
        assertEquals(2125, host.snapshot()["sampleMilli"])
        assertEquals(7093, host.snapshot()["emaMilli"])
        assertEquals(-1, host.snapshot()["trend"])
        host.dispatch(ChromeWashEmaEvent.Fit(8, 3))
        assertEquals(7875, host.snapshot()["sampleMilli"])
        assertEquals(7288, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }

    // 基准序列二：(3,1)→(9,4)，2875/2875/0，9250/4468/1。
    @Test
    fun `ic8 baseline second sequence two steps`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Fit(3, 1))
        assertEquals(2875, host.snapshot()["sampleMilli"])
        assertEquals(2875, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
        host.dispatch(ChromeWashEmaEvent.Fit(9, 4))
        assertEquals(9250, host.snapshot()["sampleMilli"])
        assertEquals(4468, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }

    // 连续上升：0 → 5000，trend 1，ema 为新样本的 1/4（1250）。
    @Test
    fun `ic8 consecutive rising trend one`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Fit(0, 0))
        host.dispatch(ChromeWashEmaEvent.Fit(5, 2))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(1250, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }

    // 连续下降：10000 → 5000，trend -1，ema 8750。
    @Test
    fun `ic8 consecutive falling trend minus one`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Fit(10, 4))
        host.dispatch(ChromeWashEmaEvent.Fit(5, 2))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(8750, host.snapshot()["emaMilli"])
        assertEquals(-1, host.snapshot()["trend"])
    }

    // 样本持平：同一字段再推一次，sample 相等，trend 0，ema 维持 5750。
    @Test
    fun `ic8 flat sample trend zero`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Fit(6, 2))
        host.dispatch(ChromeWashEmaEvent.Fit(6, 2))
        assertEquals(5750, host.snapshot()["sampleMilli"])
        assertEquals(5750, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
    }

    // Reset 归位：清空 ema 与 prevSample，trend 回 0；之后再推样本视同首样本。
    @Test
    fun `ic8 reset clears ema prev and trend`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Fit(10, 4))
        host.dispatch(ChromeWashEmaEvent.Fit(5, 2))
        host.dispatch(ChromeWashEmaEvent.Reset)
        assertEquals(ChromeWashEmaModel(0, 0, 0, 0), host.state())
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
        host.dispatch(ChromeWashEmaEvent.Fit(5, 2))
        assertEquals(5000, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
    }

    // 钳制上界：空态 Widen(200) 铬钳 10、Raise(200) 洗钳 4，各计一次钳制。
    @Test
    fun `ic8 clamp upper bounds`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Widen(200))
        host.dispatch(ChromeWashEmaEvent.Raise(200))
        assertEquals(10, host.state().chrome)
        assertEquals(4, host.state().wash)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
        assertEquals(1, host.statsSnapshot()["washClampCount"])
        assertEquals(10000, host.snapshot()["sampleMilli"])
    }

    // 钳制下界：满值后负增量把两字段都钳回 0。
    @Test
    fun `ic8 clamp lower bounds negative`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Fit(10, 4))
        host.dispatch(ChromeWashEmaEvent.Widen(-200))
        host.dispatch(ChromeWashEmaEvent.Raise(-200))
        assertEquals(0, host.state().chrome)
        assertEquals(0, host.state().wash)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // Fit 越界：999 钳到 10、-999 钳到 0，两字段各计钳制，样本按钳后值算。
    @Test
    fun `ic8 fit out of range clamps both fields`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Fit(999, -999))
        assertEquals(10, host.state().chrome)
        assertEquals(0, host.state().wash)
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
        assertEquals(1, host.statsSnapshot()["washClampCount"])
        assertEquals(7500, host.snapshot()["sampleMilli"])
    }

    // scoreMilli 恒等于 emaMilli。
    @Test
    fun `ic8 score milli equals ema milli`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Fit(5, 2))
        assertEquals(host.snapshot()["emaMilli"], host.snapshot()["scoreMilli"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // Widen 只改铬灰：4/1 → 7/1，样本 5875，ema 4187，trend 1。
    @Test
    fun `ic8 widen adjusts chrome only`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Fit(4, 1))
        host.dispatch(ChromeWashEmaEvent.Widen(3))
        assertEquals(7, host.state().chrome)
        assertEquals(1, host.state().wash)
        assertEquals(5875, host.snapshot()["sampleMilli"])
        assertEquals(4187, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }

    // Raise 只改洗涤：4/1 → 4/4，样本 5500，ema 4093，trend 1。
    @Test
    fun `ic8 raise adjusts wash only`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Fit(4, 1))
        host.dispatch(ChromeWashEmaEvent.Raise(3))
        assertEquals(4, host.state().chrome)
        assertEquals(4, host.state().wash)
        assertEquals(5500, host.snapshot()["sampleMilli"])
        assertEquals(4093, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }

    // 空态 Reset 算幂等，不计成功。
    @Test
    fun `ic8 empty reset is idempotent`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 不变式：eventTotal == success + idempotent。
    @Test
    fun `ic8 invariant event total equals success idempotent`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Widen(0))
        host.dispatch(ChromeWashEmaEvent.Fit(5, 2))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // 下跌保权：10000 → 0，ema 保留旧值 3/4，得 7500，trend -1。
    @Test
    fun `ic8 ema keeps previous three quarters on drop`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Fit(10, 4))
        host.dispatch(ChromeWashEmaEvent.Fit(0, 0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(7500, host.snapshot()["emaMilli"])
        assertEquals(-1, host.snapshot()["trend"])
    }

    // 连续多事件终态：4/1 → Widen3 → Raise3 = 7/4，样本 3625→5875→7750，ema 3625→4187→5077。
    @Test
    fun `ic8 multi event final snapshot`() {
        val host = ChromeWashEmaHost()
        host.dispatch(ChromeWashEmaEvent.Fit(4, 1))
        host.dispatch(ChromeWashEmaEvent.Widen(3))
        host.dispatch(ChromeWashEmaEvent.Raise(3))
        assertEquals(7, host.state().chrome)
        assertEquals(4, host.state().wash)
        assertEquals(7750, host.snapshot()["sampleMilli"])
        assertEquals(5077, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }
}
