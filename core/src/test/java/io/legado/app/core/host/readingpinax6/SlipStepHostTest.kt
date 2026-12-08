package io.legado.app.core.host.readingpinax6

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * readingpinax6 简牍签条状态机纯 JVM 单测。
 *
 * 判据回源 W618 §C：slips [0,36]、gap [0,10]；
 * stepGap(g) = g/6.0*0.6（g<=6），否则 0.6 + (g-6)/4.0*0.4；
 * score = round(10000.0*(0.6*slips/36.0 + 0.4*stepGap(gap)))。
 * 断言按字段全等比对，改坏即红。
 */
class SlipStepHostTest {

    // 空态：score 0.0，scoreMilli 0，事件总数 0，键序与快照声明一致。
    @Test
    fun `rp6 empty state score zero and keys`() {
        val host = SlipStepHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("slipsMilli", "gapStepMilli", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // Fit 正常路径：基准 (18,6)=5400，无钳制，success +1。
    @Test
    fun `rp6 fit normal baseline eighteen six five four zero zero`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.Fit(18, 6))
        assertEquals(18, host.state().slips)
        assertEquals(6, host.state().gap)
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["slipsClampCount"])
        assertEquals(0, host.statsSnapshot()["gapClampCount"])
        assertEquals(5400.0, host.score(), 1e-6)
        assertEquals(5400, host.snapshot()["scoreMilli"])
    }

    // ShiftSlips 正常路径：签条加增量。
    @Test
    fun `rp6 shift slips normal increases slips`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.Fit(12, 2))
        host.dispatch(SlipStepEvent.ShiftSlips(12))
        assertEquals(24, host.state().slips)
        assertEquals(2, host.state().gap)
    }

    // ShiftGap 正常路径：间距加增量。
    @Test
    fun `rp6 shift gap normal increases gap`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.Fit(12, 2))
        host.dispatch(SlipStepEvent.ShiftGap(4))
        assertEquals(12, host.state().slips)
        assertEquals(6, host.state().gap)
    }

    // 钳制上界：slips 钳 36、gap 钳 10，各计一次钳制。
    @Test
    fun `rp6 clamp upper bounds`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.ShiftSlips(200))
        host.dispatch(SlipStepEvent.ShiftGap(200))
        assertEquals(36, host.state().slips)
        assertEquals(10, host.state().gap)
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(1, host.statsSnapshot()["gapClampCount"])
    }

    // 钳制下界：负增量把两字段都钳回 0。
    @Test
    fun `rp6 clamp lower bounds`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.Fit(36, 10))
        host.dispatch(SlipStepEvent.ShiftSlips(-200))
        host.dispatch(SlipStepEvent.ShiftGap(-200))
        assertEquals(0, host.state().slips)
        assertEquals(0, host.state().gap)
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(1, host.statsSnapshot()["gapClampCount"])
    }

    // 幂等：空态 ShiftSlips(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `rp6 idempotent zero delta shift slips`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.ShiftSlips(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 基准满值：(36,10)=10000，两个归一化毫值均为 10000。
    @Test
    fun `rp6 baseline max thirty six ten ten thousand`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.Fit(36, 10))
        assertEquals(10000, host.snapshot()["slipsMilli"])
        assertEquals(10000, host.snapshot()["gapStepMilli"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 基准间距第二段：(24,8)=7200，gapStepMilli=8000。
    @Test
    fun `rp6 baseline gap second segment twenty four eight seven two zero zero`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.Fit(24, 8))
        assertEquals(7200, host.snapshot()["scoreMilli"])
        assertEquals(8000, host.snapshot()["gapStepMilli"])
    }

    // 基准：(0,3)=1200，slipsMilli 0、gapStepMilli 3000。
    @Test
    fun `rp6 baseline zero three one two zero zero`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.Fit(0, 3))
        assertEquals(1200, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["slipsMilli"])
        assertEquals(3000, host.snapshot()["gapStepMilli"])
    }

    // 基准：(12,0)=2000，gapStepMilli 0。
    @Test
    fun `rp6 baseline twelve zero two zero zero zero`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.Fit(12, 0))
        assertEquals(2000, host.snapshot()["scoreMilli"])
        assertEquals(3333, host.snapshot()["slipsMilli"])
        assertEquals(0, host.snapshot()["gapStepMilli"])
    }

    // 基准：(30,4)=6600，slipsMilli 8333、gapStepMilli 4000。
    @Test
    fun `rp6 baseline thirty four six six zero zero`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.Fit(30, 4))
        assertEquals(6600, host.snapshot()["scoreMilli"])
        assertEquals(8333, host.snapshot()["slipsMilli"])
        assertEquals(4000, host.snapshot()["gapStepMilli"])
    }

    // 快照毫值逐条：(24,8) slipsMilli 6667、gapStepMilli 8000、scoreMilli 7200。
    @Test
    fun `rp6 snapshot milli values twenty four eight`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.Fit(24, 8))
        assertEquals(6667, host.snapshot()["slipsMilli"])
        assertEquals(8000, host.snapshot()["gapStepMilli"])
        assertEquals(7200, host.snapshot()["scoreMilli"])
    }

    // Fit 负入参钳到下界：不拒绝、不抛异常，两字段各计一次钳制。
    @Test
    fun `rp6 fit negative clamped to lower bound`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.Fit(-5, -5))
        assertEquals(0, host.state().slips)
        assertEquals(0, host.state().gap)
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
        assertEquals(1, host.statsSnapshot()["gapClampCount"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：12/2 → ShiftSlips24 → ShiftGap8 = 36/10，score 10000。
    @Test
    fun `rp6 multi event final state and score`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.Fit(12, 2))
        host.dispatch(SlipStepEvent.ShiftSlips(24))
        host.dispatch(SlipStepEvent.ShiftGap(8))
        assertEquals(36, host.state().slips)
        assertEquals(10, host.state().gap)
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 不变式：eventTotal == success + idempotent。
    @Test
    fun `rp6 invariant event total equals breakdown`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.Fit(18, 6))
        host.dispatch(SlipStepEvent.ShiftSlips(0))
        host.dispatch(SlipStepEvent.Fit(-1, 3))
        host.dispatch(SlipStepEvent.ShiftGap(4))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // Reset 复原：置高后 Reset，回到全零。
    @Test
    fun `rp6 reset restores empty`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.Fit(36, 10))
        host.dispatch(SlipStepEvent.Reset)
        assertEquals(SlipStepModel(0, 0), host.state())
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 空态 Reset 算幂等。
    @Test
    fun `rp6 reset on empty is idempotent`() {
        val host = SlipStepHost()
        host.dispatch(SlipStepEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }
}
