package io.legado.app.core.host.inkchromeoxide3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkchromeoxide3 铬绿釉料状态机纯 JVM 单测。
 *
 * 判据回源 W610 §B：silica [0.0,14.0]、flux [0.0,2.0]；glassy = silica>=11.0；
 * runny = flux>=1.5；score = 0.55*(silica/14.0) + 0.45*(flux/2.0)；非有限入参拒绝。
 * 断言按字段全等比对，改坏即红。
 */
class ChromeoxideHostTest {

    // 空态：score 0.0，permille 0，统计全零。
    @Test
    fun `empty state score zero and permille zero`() {
        val host = ChromeoxideHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：silica, flux, glassy, runny, scorePermille。
    @Test
    fun `snapshot keys match model field order`() {
        val host = ChromeoxideHost()
        assertEquals(
            listOf("silica", "flux", "glassy", "runny", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Batch 正常路径：11.0/0.5 接受，glassy 置真，score 0.544643 / 5446。
    @Test
    fun `batch normal accepted without clamp`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Batch(11.0, 0.5))
        assertEquals(11.0, host.state().silica, 1e-6)
        assertEquals(0.5, host.state().flux, 1e-6)
        assertTrue(host.state().glassy)
        assertEquals(0.544643, host.score(), 1e-6)
        assertEquals(5446, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // Stoke 正常路径：硅料增加。
    @Test
    fun `stoke normal increases silica`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Batch(2.0, 0.5))
        host.dispatch(ChromeoxideEvent.Stoke(5.0))
        assertEquals(7.0, host.state().silica, 1e-6)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // Cut 正常路径：熔剂增加。
    @Test
    fun `cut normal increases flux`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Batch(2.0, 0.5))
        host.dispatch(ChromeoxideEvent.Cut(0.5))
        assertEquals(1.0, host.state().flux, 1e-6)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Batch 硅料为 NaN。
    @Test
    fun `reject batch nan silica`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Batch(Double.NaN, 0.5))
        assertEquals(0.0, host.state().silica, 1e-6)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Batch 熔剂为 +Infinity。
    @Test
    fun `reject batch positive infinity flux`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Batch(11.0, Double.POSITIVE_INFINITY))
        assertEquals(0.0, host.state().flux, 1e-6)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // 拒绝：Stoke 增量为 NaN。
    @Test
    fun `reject stoke non finite delta`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Stoke(Double.NaN))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertFalse(host.state().glassy)
    }

    // 拒绝：Cut 增量为 -Infinity。
    @Test
    fun `reject cut negative infinity delta`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Cut(Double.NEGATIVE_INFINITY))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertFalse(host.state().runny)
    }

    // 钳制上界：silica 20.0 钳到 14.0，clamped 1。
    @Test
    fun `clamp upper silica`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Batch(20.0, 1.0))
        assertEquals(14.0, host.state().silica, 1e-6)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(0.775, host.score(), 1e-6)
        assertEquals(7750, host.snapshot()["scorePermille"])
    }

    // 钳制下界：0.5 - 1.0 钳到 0.0。
    @Test
    fun `clamp lower flux`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Batch(2.0, 0.5))
        host.dispatch(ChromeoxideEvent.Cut(-1.0))
        assertEquals(0.0, host.state().flux, 1e-6)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Stoke(0.0) 与重复 Batch 均不改状态，success 不加。
    @Test
    fun `idempotent zero stoke and equal batch`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Batch(11.0, 0.5))
        host.dispatch(ChromeoxideEvent.Stoke(0.0))
        host.dispatch(ChromeoxideEvent.Batch(11.0, 0.5))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(2, host.statsSnapshot()["idempotentCount"])
    }

    // flag 置真：11.0/1.5 同时置 glassy 与 runny，两计数各 +1。
    @Test
    fun `flag set glassy and runny together`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Batch(11.0, 1.5))
        assertTrue(host.state().glassy)
        assertTrue(host.state().runny)
        assertEquals(1, host.statsSnapshot()["glassyCount"])
        assertEquals(1, host.statsSnapshot()["runnyCount"])
        assertEquals(0.769643, host.score(), 1e-6)
        assertEquals(7696, host.snapshot()["scorePermille"])
    }

    // flag 回落：低 silica 低 flux 后两 flag 归 false。
    @Test
    fun `flag fallback both false`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Batch(11.0, 1.5))
        host.dispatch(ChromeoxideEvent.Batch(5.0, 0.2))
        assertFalse(host.state().glassy)
        assertFalse(host.state().runny)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `invariant event total equals breakdown`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Batch(11.0, 0.5))
        host.dispatch(ChromeoxideEvent.Stoke(2.0))
        host.dispatch(ChromeoxideEvent.Cut(Double.NaN))
        host.dispatch(ChromeoxideEvent.Stoke(0.0))
        host.dispatch(ChromeoxideEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：回到全零全 false，flag 一并清零。
    @Test
    fun `reset restores empty and clears flags`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Batch(11.0, 1.5))
        host.dispatch(ChromeoxideEvent.Reset)
        assertEquals(ChromeoxideModel(0.0, 0.0, false, false), host.state())
        assertEquals(0, host.snapshot()["glassy"])
        assertEquals(0, host.snapshot()["runny"])
    }

    // 空态 Reset 算幂等。
    @Test
    fun `reset on empty is idempotent`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件最终 score 与 snapshot：11.0/0.5 → Cut1.99，flux 钳 2.0，runny 置真。
    @Test
    fun `multi event final score and snapshot`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Batch(11.0, 0.5))
        host.dispatch(ChromeoxideEvent.Cut(1.99))
        assertEquals(11.0, host.state().silica, 1e-6)
        assertEquals(2.0, host.state().flux, 1e-6)
        assertTrue(host.state().runny)
        assertEquals(0.882143, host.score(), 1e-6)
        assertEquals(8821, host.snapshot()["scorePermille"])
    }

    // 闸门下界：silica 10.9 < 11.0 不玻化，flux 1.4 < 1.5 不流釉。
    @Test
    fun `gates below threshold stay false`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Batch(10.9, 1.4))
        assertEquals(10.9, host.state().silica, 1e-6)
        assertEquals(1.4, host.state().flux, 1e-6)
        assertFalse(host.state().glassy)
        assertFalse(host.state().runny)
    }

    // 满分上界：silica 14.0 / flux 2.0，score 1.0、permille 10000，两 flag 置真。
    @Test
    fun `full saturation score capped at one`() {
        val host = ChromeoxideHost()
        host.dispatch(ChromeoxideEvent.Batch(14.0, 2.0))
        assertEquals(1.0, host.score(), 1e-6)
        assertEquals(10000, host.snapshot()["scorePermille"])
        assertTrue(host.state().glassy)
        assertTrue(host.state().runny)
    }
}
