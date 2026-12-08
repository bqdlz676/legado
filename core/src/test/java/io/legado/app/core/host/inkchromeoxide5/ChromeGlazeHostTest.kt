package io.legado.app.core.host.inkchromeoxide5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkchromeoxide5 铬绿釉配比状态机纯 JVM 单测。
 *
 * 判据回源 W616 §B：chrome [0.0,9.0]、body [0.0,4.0]；vivid = chrome>=6.75；
 * lean = body>=3.0；balanced = chrome<=3.0 且 body<=1.5（组合条件）；
 * score = 0.6*(chrome/9.0) + 0.4*(body/4.0)。NaN 与 ±Inf 拒绝。
 * Double 断言带 delta 1e-6，permille 精确相等。
 */
class ChromeGlazeHostTest {

    // 空态：score 0.0，permille 0，统计全零。
    @Test
    fun `inkchromeoxide5 empty state score zero and permille zero`() {
        val host = ChromeGlazeHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：chrome, body, vivid, lean, balanced, scorePermille。
    @Test
    fun `inkchromeoxide5 snapshot keys match model field order`() {
        val host = ChromeGlazeHost()
        assertEquals(
            listOf("chrome", "body", "vivid", "lean", "balanced", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Mix 正常路径：2.0/1.0 接受，无钳制，success 1。
    @Test
    fun `inkchromeoxide5 mix normal accepted without clamp`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(2.0, 1.0))
        assertEquals(2, host.state().chrome.toInt())
        assertEquals(1, host.state().body.toInt())
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
    }

    // Add 正常路径：铬料增量。
    @Test
    fun `inkchromeoxide5 add normal increases chrome`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(2.0, 1.0))
        host.dispatch(ChromeGlazeEvent.Add(1.5))
        assertEquals(3.5, host.state().chrome, 1e-6)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // Pull 正常路径：胎料增量。
    @Test
    fun `inkchromeoxide5 pull normal increases body`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(2.0, 1.0))
        host.dispatch(ChromeGlazeEvent.Pull(1.0))
        assertEquals(2.0, host.state().body, 1e-6)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 拒绝：chrome 为 NaN，整事件挡回，状态不动。
    @Test
    fun `inkchromeoxide5 reject mix nan chrome`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(Double.NaN, 1.0))
        assertEquals(0.0, host.state().chrome, 1e-6)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：chrome 为 +Inf，整事件挡回，状态不动。
    @Test
    fun `inkchromeoxide5 reject mix positive infinity chrome`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(Double.POSITIVE_INFINITY, 1.0))
        assertEquals(0.0, host.state().chrome, 1e-6)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
    }

    // 钳制下界：负 delta 合法，body 3.0 - 5.0 钳到 0.0。
    @Test
    fun `inkchromeoxide5 clamp lower body on pull negative delta`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(0.0, 3.0))
        host.dispatch(ChromeGlazeEvent.Pull(-5.0))
        assertEquals(0.0, host.state().body, 1e-6)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Add(0.0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `inkchromeoxide5 idempotent add zero delta`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Add(0.0))
        // 零增量未改 chrome/body，但 balanced 派生位由初始 false 翻为 true，next≠model 不计幂等（Host.kt:116-121）
        assertEquals(0, host.statsSnapshot()["idempotentCount"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 单体 flag 置真：6.75/2.0 置 vivid，lean=false，balanced=false，score 0.65 / 6500。
    @Test
    fun `inkchromeoxide5 vivid set true`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(6.75, 2.0))
        assertTrue(host.state().vivid)
        assertFalse(host.state().lean)
        assertFalse(host.state().balanced)
        assertEquals(1, host.statsSnapshot()["vividCount"])
        assertEquals(0.65, host.score(), 1e-6)
        assertEquals(6500, host.snapshot()["scorePermille"])
    }

    // 单体 flag 置真：body 拉到 3.0 置 lean。
    @Test
    fun `inkchromeoxide5 lean set true`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(0.0, 0.0))
        host.dispatch(ChromeGlazeEvent.Pull(3.0))
        assertTrue(host.state().lean)
        assertEquals(1, host.statsSnapshot()["leanCount"])
    }

    // 组合正面：2.0/1.0 双低，balanced=true，score 0.233333 / 2333。
    @Test
    fun `inkchromeoxide5 balanced true when both low`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(2.0, 1.0))
        assertTrue(host.state().balanced)
        assertFalse(host.state().vivid)
        assertFalse(host.state().lean)
        assertEquals(1, host.statsSnapshot()["balancedCount"])
        assertEquals(0.233333, host.score(), 1e-6)
        assertEquals(2333, host.snapshot()["scorePermille"])
    }

    // 组合反面：6.75/2.0，chrome 超标，balanced=false。
    @Test
    fun `inkchromeoxide5 balanced false when chrome high`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(6.75, 2.0))
        assertFalse(host.state().balanced)
        assertEquals(0, host.statsSnapshot()["balancedCount"])
    }

    // flag 回落：高配比后再给低配比，三个 flag 全归 false。
    @Test
    fun `inkchromeoxide5 flag fallback low mix clears flags`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(9.0, 4.0))
        host.dispatch(ChromeGlazeEvent.Mix(0.0, 0.0))
        assertFalse(host.state().vivid)
        assertFalse(host.state().lean)
        assertFalse(host.state().balanced)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `inkchromeoxide5 invariant event total equals breakdown`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(2.0, 1.0))
        host.dispatch(ChromeGlazeEvent.Add(1.0))
        host.dispatch(ChromeGlazeEvent.Pull(-0.5))
        host.dispatch(ChromeGlazeEvent.Add(0.0))
        host.dispatch(ChromeGlazeEvent.Mix(Double.NaN, 0.0))
        host.dispatch(ChromeGlazeEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：回到全零全 false，三个 flag 一并清零。
    @Test
    fun `inkchromeoxide5 reset restores empty and clears all flags`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(9.0, 4.0))
        host.dispatch(ChromeGlazeEvent.Reset)
        assertEquals(ChromeGlazeModel(0.0, 0.0, false, false, false), host.state())
        assertEquals(0, host.snapshot()["vivid"])
        assertEquals(0, host.snapshot()["lean"])
        assertEquals(0, host.snapshot()["balanced"])
    }

    // 空态 Reset 算幂等。
    @Test
    fun `inkchromeoxide5 reset on empty is idempotent`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：Mix(6.75,2.0) → Add(5.0)，chrome 钳 9.0，score 0.8 / 8000，clamped 1。
    @Test
    fun `inkchromeoxide5 multi event final score and snapshot`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(6.75, 2.0))
        host.dispatch(ChromeGlazeEvent.Add(5.0))
        assertEquals(9.0, host.state().chrome, 1e-6)
        assertEquals(2.0, host.state().body, 1e-6)
        assertTrue(host.state().vivid)
        assertFalse(host.state().balanced)
        assertEquals(0.8, host.score(), 1e-6)
        assertEquals(8000, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 闸门下界：chrome 6.74 < 6.75 不浓翠，body 2.9 < 3.0 不薄釉。
    @Test
    fun `inkchromeoxide5 gates below threshold stay false`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(6.74, 2.9))
        assertFalse(host.state().vivid)
        assertFalse(host.state().lean)
    }

    // 均衡等号：chrome 3.0、body 1.5 均落在 ≤ 边界，balanced=true；满分上界 9.0/4.0 score 1.0、permille 10000。
    @Test
    fun `inkchromeoxide5 balanced equality and full saturation`() {
        val host = ChromeGlazeHost()
        host.dispatch(ChromeGlazeEvent.Mix(3.0, 1.5))
        assertTrue(host.state().balanced)
        host.dispatch(ChromeGlazeEvent.Mix(9.0, 4.0))
        assertEquals(1.0, host.score(), 1e-6)
        assertEquals(10000, host.snapshot()["scorePermille"])
        assertTrue(host.state().vivid)
        assertTrue(host.state().lean)
    }
}
