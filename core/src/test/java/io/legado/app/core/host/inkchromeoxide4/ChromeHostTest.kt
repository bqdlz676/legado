package io.legado.app.core.host.inkchromeoxide4

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkchromeoxide4 铬绿釉状态机纯 JVM 单测。
 *
 * 判据回源 W613 §B：chrome [0.0,8.0]、body [0.0,5.0]；vivid = chrome>=6.5；
 * lean = body>=3.5；score = 0.5*(chrome/8.0) + 0.5*(body/5.0)；NaN 与 ±Inf 拒绝。
 * 断言按字段全等比对；Double 断言带 delta 1e-6，permille 精确相等。
 */
class ChromeHostTest {

    // 空态：score 0.0，permille 0，统计全零。
    @Test
    fun `inkchromeoxide4 empty state score zero and permille zero`() {
        val host = ChromeHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：chrome, body, vivid, lean, scorePermille。
    @Test
    fun `inkchromeoxide4 snapshot keys match model field order`() {
        val host = ChromeHost()
        assertEquals(
            listOf("chrome", "body", "vivid", "lean", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Mix 正常路径：6.5/2.5 接受，vivid 置真，无钳制，score 0.65625 / 6563。
    @Test
    fun `inkchromeoxide4 mix normal accepted without clamp`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(6.5, 2.5))
        assertEquals(6.5, host.state().chrome, 1e-6)
        assertEquals(2.5, host.state().body, 1e-6)
        assertTrue(host.state().vivid)
        assertEquals(0.65625, host.score(), 1e-6)
        assertEquals(6563, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
    }

    // Add 正常路径：铬量增量。
    @Test
    fun `inkchromeoxide4 add normal increases chrome`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(4.0, 2.0))
        host.dispatch(ChromeEvent.Add(1.5))
        assertEquals(5.5, host.state().chrome, 1e-6)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // Pull 正常路径：釉底量增量。
    @Test
    fun `inkchromeoxide4 pull normal increases body`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(4.0, 2.0))
        host.dispatch(ChromeEvent.Pull(1.0))
        assertEquals(3.0, host.state().body, 1e-6)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 拒绝：chrome 为 NaN，整事件挡回，状态不动。
    @Test
    fun `inkchromeoxide4 reject mix NaN chrome`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(Double.NaN, 2.0))
        assertEquals(0.0, host.state().chrome, 1e-6)
        assertEquals(0.0, host.state().body, 1e-6)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：body 为 +Inf，整事件挡回。
    @Test
    fun `inkchromeoxide4 reject mix positive infinity body`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(4.0, Double.POSITIVE_INFINITY))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertFalse(host.state().lean)
    }

    // 钳制上界：chrome 6.0 + 5.0 钳到 8.0，vivid 置真，clamped 1。
    @Test
    fun `inkchromeoxide4 clamp upper chrome on add`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(6.0, 2.0))
        host.dispatch(ChromeEvent.Add(5.0))
        assertEquals(8.0, host.state().chrome, 1e-6)
        assertTrue(host.state().vivid)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(1, host.statsSnapshot()["vividCount"])
    }

    // 钳制下界：负 delta 合法，chrome 与 body 各减到越界后钳到 0.0。
    @Test
    fun `inkchromeoxide4 clamp lower bounds negative delta both fields`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(3.0, 2.0))
        host.dispatch(ChromeEvent.Add(-10.0))
        host.dispatch(ChromeEvent.Pull(-10.0))
        assertEquals(0.0, host.state().chrome, 1e-6)
        assertEquals(0.0, host.state().body, 1e-6)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 钳制上界：body 2.5 + 5.0 钳到 5.0，lean 置真。
    @Test
    fun `inkchromeoxide4 clamp upper body on pull`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(6.5, 2.5))
        host.dispatch(ChromeEvent.Pull(5.0))
        assertEquals(5.0, host.state().body, 1e-6)
        assertTrue(host.state().lean)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Add(0.0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `inkchromeoxide4 idempotent add zero delta`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Add(0.0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 幂等：Mix 与当前规格完全相等。
    @Test
    fun `inkchromeoxide4 idempotent mix equal current`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(4.0, 2.0))
        host.dispatch(ChromeEvent.Mix(4.0, 2.0))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // flag 置真：6.5/3.5 同时置 vivid 与 lean，两计数各 +1。
    @Test
    fun `inkchromeoxide4 flag set vivid and lean together`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(6.5, 3.5))
        assertTrue(host.state().vivid)
        assertTrue(host.state().lean)
        assertEquals(1, host.statsSnapshot()["vividCount"])
        assertEquals(1, host.statsSnapshot()["leanCount"])
    }

    // flag 回落：低 chrome 低 body 后两 flag 归 false。
    @Test
    fun `inkchromeoxide4 flag fallback both false`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(8.0, 5.0))
        host.dispatch(ChromeEvent.Mix(2.0, 1.0))
        assertFalse(host.state().vivid)
        assertFalse(host.state().lean)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `inkchromeoxide4 invariant event total equals breakdown`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(4.0, 2.0))
        host.dispatch(ChromeEvent.Add(1.0))
        host.dispatch(ChromeEvent.Pull(-3.0))
        host.dispatch(ChromeEvent.Add(0.0))
        host.dispatch(ChromeEvent.Mix(Double.NaN, 1.0))
        host.dispatch(ChromeEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：回到全零全 false，flag 一并清零。
    @Test
    fun `inkchromeoxide4 reset restores empty and clears flags`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(8.0, 5.0))
        host.dispatch(ChromeEvent.Reset)
        assertEquals(ChromeModel(0.0, 0.0, false, false), host.state())
        assertEquals(0, host.snapshot()["vivid"])
        assertEquals(0, host.snapshot()["lean"])
    }

    // 空态 Reset 算幂等。
    @Test
    fun `inkchromeoxide4 reset on empty is idempotent`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：Mix(6.5,2.5) → Pull(5.0)，body 钳 5.0，score 0.90625 / 9063。
    @Test
    fun `inkchromeoxide4 multi event final score and snapshot`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(6.5, 2.5))
        host.dispatch(ChromeEvent.Pull(5.0))
        assertEquals(6.5, host.state().chrome, 1e-6)
        assertEquals(5.0, host.state().body, 1e-6)
        assertEquals(0.90625, host.score(), 1e-6)
        assertEquals(9063, host.snapshot()["scorePermille"])
        assertTrue(host.state().vivid)
        assertTrue(host.state().lean)
    }

    // 闸门下界：chrome 6.4 < 6.5 不浓艳，body 3.4 < 3.5 不薄釉。
    @Test
    fun `inkchromeoxide4 gates below threshold stay false`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(6.4, 3.4))
        assertEquals(6.4, host.state().chrome, 1e-6)
        assertEquals(3.4, host.state().body, 1e-6)
        assertFalse(host.state().vivid)
        assertFalse(host.state().lean)
    }

    // 满分上界：chrome 8.0 / body 5.0，score 1.0、permille 10000，两 flag 置真。
    @Test
    fun `inkchromeoxide4 full saturation score capped at one`() {
        val host = ChromeHost()
        host.dispatch(ChromeEvent.Mix(8.0, 5.0))
        assertEquals(1.0, host.score(), 1e-6)
        assertEquals(10000, host.snapshot()["scorePermille"])
        assertTrue(host.state().vivid)
        assertTrue(host.state().lean)
    }
}
