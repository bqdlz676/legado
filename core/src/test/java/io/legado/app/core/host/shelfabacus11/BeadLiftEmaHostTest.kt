package io.legado.app.core.host.shelfabacus11

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * shelfabacus11 算珠抬升状态机纯 JVM 单测。
 *
 * 判据回源 W621 §A：bead [0,24]、lift [0,16]；
 * sampleMilli = round(7000.0*bead/24.0 + 3000.0*lift/16.0)；
 * 整数 EMA N=4：首样本 ema=sample，之后 ema=(ema*3+sample)/4（Int 除法向下取整）；
 * trend 首样本 0，之后样本大于上一次为 1、小于为 -1、相等为 0；scoreMilli=emaMilli。
 * 断言按字段全等比对，改坏即红。
 */
class BeadLiftEmaHostTest {

    // 空态：sample/ema/trend/score 全 0，事件总数 0，键序与快照声明一致。
    @Test
    fun `ab11 empty state zero and keys`() {
        val host = BeadLiftEmaHost()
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
    fun `ab11 first sample initializes ema equal sample`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Fit(24, 16))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 基准序列一：(24,16)→(12,8)→(0,0)→(18,12)，逐次命中 sample/ema/trend。
    @Test
    fun `ab11 baseline sequence four steps`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Fit(24, 16))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
        host.dispatch(BeadLiftEmaEvent.Fit(12, 8))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(8750, host.snapshot()["emaMilli"])
        assertEquals(-1, host.snapshot()["trend"])
        host.dispatch(BeadLiftEmaEvent.Fit(0, 0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(6562, host.snapshot()["emaMilli"])
        assertEquals(-1, host.snapshot()["trend"])
        host.dispatch(BeadLiftEmaEvent.Fit(18, 12))
        assertEquals(7500, host.snapshot()["sampleMilli"])
        assertEquals(6796, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }

    // 基准序列二：(6,4)→(12,8)，2500/2500/0，5000/3125/1。
    @Test
    fun `ab11 baseline second sequence two steps`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Fit(6, 4))
        assertEquals(2500, host.snapshot()["sampleMilli"])
        assertEquals(2500, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
        host.dispatch(BeadLiftEmaEvent.Fit(12, 8))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(3125, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }

    // 连续上升：0 → 5000，trend 1，ema 为新样本的 1/4（1250）。
    @Test
    fun `ab11 consecutive rising trend one`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Fit(0, 0))
        host.dispatch(BeadLiftEmaEvent.Fit(12, 8))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(1250, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }

    // 连续下降：10000 → 5000，trend -1，ema 8750。
    @Test
    fun `ab11 consecutive falling trend minus one`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Fit(24, 16))
        host.dispatch(BeadLiftEmaEvent.Fit(12, 8))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(8750, host.snapshot()["emaMilli"])
        assertEquals(-1, host.snapshot()["trend"])
    }

    // 样本持平：同一字段再推一次，sample 相等，trend 0，ema 维持 4042。
    @Test
    fun `ab11 flat sample trend zero`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Fit(10, 6))
        host.dispatch(BeadLiftEmaEvent.Fit(10, 6))
        assertEquals(4042, host.snapshot()["sampleMilli"])
        assertEquals(4042, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
    }

    // Reset 归位：清空 ema 与 prevSample，trend 回 0；之后再推样本视同首样本。
    @Test
    fun `ab11 reset clears ema prev and trend`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Fit(24, 16))
        host.dispatch(BeadLiftEmaEvent.Fit(12, 8))
        host.dispatch(BeadLiftEmaEvent.Reset)
        assertEquals(BeadLiftEmaModel(0, 0, 0, 0), host.state())
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
        host.dispatch(BeadLiftEmaEvent.Fit(12, 8))
        assertEquals(5000, host.snapshot()["emaMilli"])
        assertEquals(0, host.snapshot()["trend"])
    }

    // 钳制上界：空态 Widen(200) 珠钳 24、Raise(200) 升钳 16，各计一次钳制。
    @Test
    fun `ab11 clamp upper bounds`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Widen(200))
        host.dispatch(BeadLiftEmaEvent.Raise(200))
        assertEquals(24, host.state().bead)
        assertEquals(16, host.state().lift)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
        assertEquals(1, host.statsSnapshot()["liftClampCount"])
        assertEquals(10000, host.snapshot()["sampleMilli"])
    }

    // 钳制下界：满值后负增量把两字段都钳回 0。
    @Test
    fun `ab11 clamp lower bounds negative`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Fit(24, 16))
        host.dispatch(BeadLiftEmaEvent.Widen(-200))
        host.dispatch(BeadLiftEmaEvent.Raise(-200))
        assertEquals(0, host.state().bead)
        assertEquals(0, host.state().lift)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // Fit 越界：999 钳到 24、-999 钳到 0，两字段各计钳制，样本按钳后值算。
    @Test
    fun `ab11 fit out of range clamps both fields`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Fit(999, -999))
        assertEquals(24, host.state().bead)
        assertEquals(0, host.state().lift)
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
        assertEquals(1, host.statsSnapshot()["liftClampCount"])
        assertEquals(7000, host.snapshot()["sampleMilli"])
    }

    // scoreMilli 恒等于 emaMilli。
    @Test
    fun `ab11 score milli equals ema milli`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Fit(12, 8))
        assertEquals(host.snapshot()["emaMilli"], host.snapshot()["scoreMilli"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // Widen 只改算珠：10/6 → 14/6，样本 5208，ema 4333，trend 1。
    @Test
    fun `ab11 widen adjusts bead only`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Fit(10, 6))
        host.dispatch(BeadLiftEmaEvent.Widen(4))
        assertEquals(14, host.state().bead)
        assertEquals(6, host.state().lift)
        assertEquals(5208, host.snapshot()["sampleMilli"])
        assertEquals(4333, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }

    // Raise 只改抬升：10/6 → 10/10，样本 4792，ema 4229，trend 1。
    @Test
    fun `ab11 raise adjusts lift only`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Fit(10, 6))
        host.dispatch(BeadLiftEmaEvent.Raise(4))
        assertEquals(10, host.state().bead)
        assertEquals(10, host.state().lift)
        assertEquals(4792, host.snapshot()["sampleMilli"])
        assertEquals(4229, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }

    // 空态 Reset 算幂等，不计成功。
    @Test
    fun `ab11 empty reset is idempotent`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 不变式：eventTotal == success + idempotent。
    @Test
    fun `ab11 invariant event total equals success idempotent`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Widen(0))
        host.dispatch(BeadLiftEmaEvent.Fit(12, 8))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // 下跌保权：10000 → 0，ema 保留旧值 3/4，得 7500，trend -1。
    @Test
    fun `ab11 ema keeps previous three quarters on drop`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Fit(24, 16))
        host.dispatch(BeadLiftEmaEvent.Fit(0, 0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(7500, host.snapshot()["emaMilli"])
        assertEquals(-1, host.snapshot()["trend"])
    }

    // 连续多事件终态：8/4 → Widen8 → Raise8 = 16/12，样本 3083→5417→6917，ema 3083→3666→4478。
    @Test
    fun `ab11 multi event final snapshot`() {
        val host = BeadLiftEmaHost()
        host.dispatch(BeadLiftEmaEvent.Fit(8, 4))
        host.dispatch(BeadLiftEmaEvent.Widen(8))
        host.dispatch(BeadLiftEmaEvent.Raise(8))
        assertEquals(16, host.state().bead)
        assertEquals(12, host.state().lift)
        assertEquals(6917, host.snapshot()["sampleMilli"])
        assertEquals(4478, host.snapshot()["emaMilli"])
        assertEquals(1, host.snapshot()["trend"])
    }
}
