package io.legado.app.core.host.inkpalegreen2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkpalegreen2 颜料稀释状态机纯 JVM 单测。
 *
 * 判据回源 W609 §B：oxide [0.0,10.0]、dilution [0.0,1.0]；
 * saturated = oxide>=8.0；pale = dilution>=0.75；
 * score = 0.65*(oxide/10.0) + 0.35*dilution；NaN/±Infinity 拒绝。
 */
class PalegreenHostTest {

    // 空态：score 0.0，permille 0，统计全零。
    @Test
    fun `palegreen empty state score zero`() {
        val host = PalegreenHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：oxide, dilution, saturated, pale, scorePermille。
    @Test
    fun `palegreen snapshot keys match model field order`() {
        val host = PalegreenHost()
        assertEquals(
            listOf("oxide", "dilution", "saturated", "pale", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Mix 正常路径：8.0/0.5 饱和，score 0.695。
    @Test
    fun `mix normal accepted`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(8.0, 0.5))
        assertTrue(host.state().saturated)
        assertEquals(0.695, host.score(), 1e-6)
        assertEquals(6950, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // Thin 正常路径：稀释度加成，到 1.0 判 pale。
    @Test
    fun `thin normal increases dilution`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(8.0, 0.5))
        host.dispatch(PalegreenEvent.Thin(0.5))
        assertEquals(1.0, host.state().dilution, 1e-6)
        assertTrue(host.state().pale)
        assertEquals(0.87, host.score(), 1e-6)
        assertEquals(8700, host.snapshot()["scorePermille"])
    }

    // Fortify 正常路径：独立事件类型，共用稀释度加成实现。
    @Test
    fun `fortify normal shares dilution delta`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(4.0, 0.5))
        host.dispatch(PalegreenEvent.Fortify(0.1))
        assertEquals(0.6, host.state().dilution, 1e-6)
        assertFalse(host.state().pale)
    }

    // Reset 复原：回到 0.0/0.0 全 false。
    @Test
    fun `palegreen reset restores empty state`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(8.0, 0.5))
        host.dispatch(PalegreenEvent.Reset)
        assertEquals(PalegreenModel(0.0, 0.0, false, false), host.state())
    }

    // 拒绝：oxide 为 NaN。
    @Test
    fun `reject nan oxide`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(Double.NaN, 0.3))
        assertEquals(0.0, host.state().oxide, 1e-6)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：dilution 为 +Infinity。
    @Test
    fun `reject positive infinity dilution`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(8.0, Double.POSITIVE_INFINITY))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0.0, host.state().dilution, 1e-6)
    }

    // 拒绝：delta 为 -Infinity。
    @Test
    fun `reject negative infinity delta`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Fortify(Double.NEGATIVE_INFINITY))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // 钳制上界：dilution 2.0 钳到 1.0，clamped 1，score 0.61。
    @Test
    fun `clamp upper dilution`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(4.0, 2.0))
        assertEquals(1.0, host.state().dilution, 1e-6)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(0.61, host.score(), 1e-6)
        assertEquals(6100, host.snapshot()["scorePermille"])
    }

    // 钳制下界：Thin 负向过量，dilution 钳到 0.0。
    @Test
    fun `clamp lower dilution`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(4.0, 0.3))
        host.dispatch(PalegreenEvent.Thin(-2.0))
        assertEquals(0.0, host.state().dilution, 1e-6)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Thin(0.0) 状态不变，idempotent +1。
    @Test
    fun `idempotent thin zero`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Thin(0.0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 幂等：Mix 与当前规格完全相等。
    @Test
    fun `idempotent mix equal`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(8.0, 0.5))
        host.dispatch(PalegreenEvent.Mix(8.0, 0.5))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // flag 置真：oxide>=8.0 且 dilution>=0.75，两 flag 计数各 +1。
    @Test
    fun `flag set saturated and pale`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(8.0, 0.8))
        assertTrue(host.state().saturated)
        assertTrue(host.state().pale)
        assertEquals(1, host.statsSnapshot()["saturatedCount"])
        assertEquals(1, host.statsSnapshot()["paleCount"])
    }

    // flag 回落：低 oxide 低 dilution 后两 flag 归 false。
    @Test
    fun `palegreen flag fallback both false`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(8.0, 0.8))
        host.dispatch(PalegreenEvent.Mix(1.0, 0.1))
        assertFalse(host.state().saturated)
        assertFalse(host.state().pale)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `palegreen invariant event total equals breakdown`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(8.0, 0.5))
        host.dispatch(PalegreenEvent.Thin(0.1))
        host.dispatch(PalegreenEvent.Mix(Double.NaN, 0.2))
        host.dispatch(PalegreenEvent.Thin(0.0))
        host.dispatch(PalegreenEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // 空态 Reset 算幂等。
    @Test
    fun `palegreen reset on empty is idempotent`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件最终 score 与 snapshot：6.0/0.4 → Thin0.2 → Fortify-0.1 = 6.0/0.5。
    @Test
    fun `palegreen multi event final score and snapshot`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(6.0, 0.4))
        host.dispatch(PalegreenEvent.Thin(0.2))
        host.dispatch(PalegreenEvent.Fortify(-0.1))
        assertEquals(6.0, host.state().oxide, 1e-6)
        assertEquals(0.5, host.state().dilution, 1e-6)
        assertEquals(0.565, host.score(), 1e-6)
        assertEquals(5650, host.snapshot()["scorePermille"])
        assertFalse(host.state().saturated)
        assertFalse(host.state().pale)
    }

    @Test
    fun `oxide clamps upper ten and lower zero`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(20.0, 0.5))
        assertEquals(10.0, host.state().oxide, 1e-6)
        assertTrue(host.state().saturated)
        host.dispatch(PalegreenEvent.Mix(-3.0, 0.2))
        assertEquals(0.0, host.state().oxide, 1e-6)
    }

    @Test
    fun `reset retains success saturated pale counters and clears model`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(8.0, 0.8))
        host.dispatch(PalegreenEvent.Reset)
        assertEquals(PalegreenModel(0.0, 0.0, false, false), host.state())
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["saturatedCount"])
        assertEquals(1, host.statsSnapshot()["paleCount"])
    }

    @Test
    fun `mixed batch tallies success clamped rejected idempotent`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(4.0, 0.3))
        host.dispatch(PalegreenEvent.Thin(-2.0))
        host.dispatch(PalegreenEvent.Mix(Double.NaN, 0.2))
        host.dispatch(PalegreenEvent.Thin(0.0))
        val s = host.statsSnapshot()
        assertEquals(4, s["eventTotal"])
        assertEquals(1, s["successCount"])
        assertEquals(1, s["clampedCount"])
        assertEquals(1, s["rejectedCount"])
        assertEquals(1, s["idempotentCount"])
    }

    @Test
    fun `dilution-only delta keeps prior saturated flag`() {
        val host = PalegreenHost()
        host.dispatch(PalegreenEvent.Mix(9.0, 0.2))
        host.dispatch(PalegreenEvent.Fortify(-0.1))
        assertTrue(host.state().saturated)
        assertEquals(9.0, host.state().oxide, 1e-6)
    }
}
