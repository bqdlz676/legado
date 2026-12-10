package io.legado.app.core.host.inkchromeoxide6

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkchromeoxide6 铬面胎体状态机纯 JVM 单测。
 *
 * 判据回源 W618 §B：chrome [0,10]、body [0,5]；
 * score = round(10000.0*(0.55*chrome/10.0 + 0.45*body/5.0))。
 * 断言按字段全等比对，改坏即红。
 */
class ChromeBodyHostTest {

    // 空态：score 0.0，scoreMilli 0，事件总数 0，键序与快照声明一致。
    @Test
    fun `ic6 empty state score zero and keys`() {
        val host = ChromeBodyHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("chromeMilli", "bodyMilli", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // Fit 正常路径：基准 (6,4)=6900，无钳制，success +1。
    @Test
    fun `ic6 fit normal baseline six four six nine zero zero`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.Fit(6, 4))
        assertEquals(6, host.state().chrome)
        assertEquals(4, host.state().body)
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["chromeClampCount"])
        assertEquals(0, host.statsSnapshot()["bodyClampCount"])
        assertEquals(6900.0, host.score(), 1e-6)
        assertEquals(6900, host.snapshot()["scoreMilli"])
    }

    // ShiftChrome 正常路径：铬面加增量。
    @Test
    fun `ic6 shift chrome normal increases chrome`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.Fit(6, 2))
        host.dispatch(ChromeBodyEvent.ShiftChrome(3))
        assertEquals(9, host.state().chrome)
        assertEquals(2, host.state().body)
    }

    // ShiftBody 正常路径：胎体加增量。
    @Test
    fun `ic6 shift body normal increases body`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.Fit(6, 2))
        host.dispatch(ChromeBodyEvent.ShiftBody(2))
        assertEquals(6, host.state().chrome)
        assertEquals(4, host.state().body)
    }

    // 钳制上界：chrome 钳 10、body 钳 5，各计一次钳制。
    @Test
    fun `ic6 clamp upper bounds`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.ShiftChrome(200))
        host.dispatch(ChromeBodyEvent.ShiftBody(200))
        assertEquals(10, host.state().chrome)
        assertEquals(5, host.state().body)
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
        assertEquals(1, host.statsSnapshot()["bodyClampCount"])
    }

    // 钳制下界：负增量把两字段都钳回 0。
    @Test
    fun `ic6 clamp lower bounds`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.Fit(10, 5))
        host.dispatch(ChromeBodyEvent.ShiftChrome(-200))
        host.dispatch(ChromeBodyEvent.ShiftBody(-200))
        assertEquals(0, host.state().chrome)
        assertEquals(0, host.state().body)
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
        assertEquals(1, host.statsSnapshot()["bodyClampCount"])
    }

    // 幂等：空态 ShiftChrome(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `ic6 idempotent zero delta shift chrome`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.ShiftChrome(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 基准满值：(10,5)=10000，两个归一化毫值均为 10000。
    @Test
    fun `ic6 baseline max ten five ten thousand`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.Fit(10, 5))
        assertEquals(10000, host.snapshot()["chromeMilli"])
        assertEquals(10000, host.snapshot()["bodyMilli"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 基准：(2,1)=2000，chromeMilli 2000、bodyMilli 2000。
    @Test
    fun `ic6 baseline two one two zero zero zero`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.Fit(2, 1))
        assertEquals(2000, host.snapshot()["scoreMilli"])
        assertEquals(2000, host.snapshot()["chromeMilli"])
        assertEquals(2000, host.snapshot()["bodyMilli"])
    }

    // 基准零值：(0,0)=0；空态 Fit(0,0) 无钳制算幂等。
    @Test
    fun `ic6 baseline zero zero`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.Fit(0, 0))
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 基准：(10,0)=5500，胎体毫值 0。
    @Test
    fun `ic6 baseline ten zero five five zero zero`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.Fit(10, 0))
        assertEquals(5500, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["bodyMilli"])
    }

    // 基准：(5,5)=7250，chromeMilli 5000、bodyMilli 10000。
    @Test
    fun `ic6 baseline five five seven two five zero`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.Fit(5, 5))
        assertEquals(7250, host.snapshot()["scoreMilli"])
        assertEquals(5000, host.snapshot()["chromeMilli"])
        assertEquals(10000, host.snapshot()["bodyMilli"])
    }

    // 快照毫值逐条：(6,4) chromeMilli 6000、bodyMilli 8000、scoreMilli 6900。
    @Test
    fun `ic6 snapshot milli values six four`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.Fit(6, 4))
        assertEquals(6000, host.snapshot()["chromeMilli"])
        assertEquals(8000, host.snapshot()["bodyMilli"])
        assertEquals(6900, host.snapshot()["scoreMilli"])
    }

    // Fit 负入参钳到下界：不拒绝、不抛异常，两字段各计一次钳制。
    @Test
    fun `ic6 fit negative clamped to lower bound`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.Fit(-5, -5))
        assertEquals(0, host.state().chrome)
        assertEquals(0, host.state().body)
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
        assertEquals(1, host.statsSnapshot()["bodyClampCount"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：6/2 → ShiftChrome4 → ShiftBody3 = 10/5，score 10000。
    @Test
    fun `ic6 multi event final state and score`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.Fit(6, 2))
        host.dispatch(ChromeBodyEvent.ShiftChrome(4))
        host.dispatch(ChromeBodyEvent.ShiftBody(3))
        assertEquals(10, host.state().chrome)
        assertEquals(5, host.state().body)
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 不变式：eventTotal == success + idempotent。
    @Test
    fun `ic6 invariant event total equals breakdown`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.Fit(6, 4))
        host.dispatch(ChromeBodyEvent.ShiftChrome(0))
        host.dispatch(ChromeBodyEvent.Fit(-1, 2))
        host.dispatch(ChromeBodyEvent.ShiftBody(2))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // Reset 复原：置高后 Reset，回到全零。
    @Test
    fun `ic6 reset restores empty`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.Fit(10, 5))
        host.dispatch(ChromeBodyEvent.Reset)
        assertEquals(ChromeBodyModel(0, 0), host.state())
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 空态 Reset 算幂等。
    @Test
    fun `ic6 reset on empty is idempotent`() {
        val host = ChromeBodyHost()
        host.dispatch(ChromeBodyEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }
}
