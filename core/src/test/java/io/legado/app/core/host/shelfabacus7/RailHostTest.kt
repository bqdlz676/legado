package io.legado.app.core.host.shelfabacus7

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfabacus7 算板档位与珠数状态机纯 JVM 单测。
 *
 * 判据回源 W613 §A：rail [0,12]、bead [0,20]；fullRail = rail>=10；
 * heavyBead = bead>=16；score = 0.4*(rail/12.0) + 0.6*(bead/20.0)。
 * 断言按字段全等比对，改坏即红；Double 断言带 delta 1e-6，permille 精确相等。
 */
class RailHostTest {

    // 空态：score 0.0，permille 0，统计全零。
    @Test
    fun `shelfabacus7 empty state score zero and permille zero`() {
        val host = RailHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：rail, bead, fullRail, heavyBead, scorePermille。
    @Test
    fun `shelfabacus7 snapshot keys match model field order`() {
        val host = RailHost()
        assertEquals(
            listOf("rail", "bead", "fullRail", "heavyBead", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Set 正常路径：6/10 接受，无钳制，success 1，score 0.5 / 5000。
    @Test
    fun `shelfabacus7 set normal accepted without clamp`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(6, 10))
        assertEquals(6, host.state().rail)
        assertEquals(10, host.state().bead)
        assertEquals(0.5, host.score(), 1e-6)
        assertEquals(5000, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
    }

    // Slide 正常路径：珠数增量。
    @Test
    fun `shelfabacus7 slide normal increases bead`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(6, 10))
        host.dispatch(RailEvent.Slide(4))
        assertEquals(14, host.state().bead)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // Lift 正常路径：档位增量。
    @Test
    fun `shelfabacus7 lift normal increases rail`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(6, 10))
        host.dispatch(RailEvent.Lift(2))
        assertEquals(8, host.state().rail)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Set 负 rail 或负 bead，两条均被挡回，状态不动。
    @Test
    fun `shelfabacus7 reject set negative rail and bead`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(-1, 10))
        host.dispatch(RailEvent.Set(6, -1))
        assertEquals(0, host.state().rail)
        assertEquals(0, host.state().bead)
        assertEquals(2, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 钳制上界：bead 10 + 20 钳到 20，heavyBead 置真，clamped 1。
    @Test
    fun `shelfabacus7 clamp upper bead on slide`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(6, 10))
        host.dispatch(RailEvent.Slide(20))
        assertEquals(20, host.state().bead)
        assertTrue(host.state().heavyBead)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(1, host.statsSnapshot()["heavyBeadCount"])
    }

    // 钳制下界：负 delta 合法，bead 5 - 10 钳到 0。
    @Test
    fun `shelfabacus7 clamp lower bead on slide negative delta`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(6, 5))
        host.dispatch(RailEvent.Slide(-10))
        assertEquals(0, host.state().bead)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(0, host.snapshot()["scorePermille"])
    }

    // 钳制上界：rail 6 + 10 钳到 12，fullRail 置真。
    @Test
    fun `shelfabacus7 clamp upper rail on lift`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(6, 10))
        host.dispatch(RailEvent.Lift(10))
        assertEquals(12, host.state().rail)
        assertTrue(host.state().fullRail)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(1, host.statsSnapshot()["fullRailCount"])
    }

    // 钳制下界：负 delta 合法，rail 6 - 10 钳到 0。
    @Test
    fun `shelfabacus7 clamp lower rail on lift negative delta`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(6, 5))
        host.dispatch(RailEvent.Lift(-10))
        assertEquals(0, host.state().rail)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Slide(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `shelfabacus7 idempotent slide zero delta`() {
        val host = RailHost()
        host.dispatch(RailEvent.Slide(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 幂等：Set 与当前规格完全相等。
    @Test
    fun `shelfabacus7 idempotent set equal current`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(6, 10))
        host.dispatch(RailEvent.Set(6, 10))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // flag 置真：10/16 同时置 fullRail 与 heavyBead，两计数各 +1。
    @Test
    fun `shelfabacus7 flag set full rail and heavy bead together`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(10, 16))
        assertTrue(host.state().fullRail)
        assertTrue(host.state().heavyBead)
        assertEquals(1, host.statsSnapshot()["fullRailCount"])
        assertEquals(1, host.statsSnapshot()["heavyBeadCount"])
    }

    // flag 回落：低 rail 低 bead 后两 flag 归 false。
    @Test
    fun `shelfabacus7 flag fallback both false`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(12, 20))
        host.dispatch(RailEvent.Set(3, 5))
        assertFalse(host.state().fullRail)
        assertFalse(host.state().heavyBead)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `shelfabacus7 invariant event total equals breakdown`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(6, 10))
        host.dispatch(RailEvent.Slide(2))
        host.dispatch(RailEvent.Lift(-5))
        host.dispatch(RailEvent.Slide(0))
        host.dispatch(RailEvent.Set(-1, 0))
        host.dispatch(RailEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：回到全零全 false，flag 一并清零。
    @Test
    fun `shelfabacus7 reset restores empty and clears flags`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(12, 20))
        host.dispatch(RailEvent.Reset)
        assertEquals(RailModel(0, 0, false, false), host.state())
        assertEquals(0, host.snapshot()["fullRail"])
        assertEquals(0, host.snapshot()["heavyBead"])
    }

    // 空态 Reset 算幂等。
    @Test
    fun `shelfabacus7 reset on empty is idempotent`() {
        val host = RailHost()
        host.dispatch(RailEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：Set(6,10) → Lift(5)，rail 11、bead 10，score 0.666667 / 6667。
    @Test
    fun `shelfabacus7 multi event final score and snapshot`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(6, 10))
        host.dispatch(RailEvent.Lift(5))
        assertEquals(11, host.state().rail)
        assertEquals(10, host.state().bead)
        assertEquals(0.666667, host.score(), 1e-6)
        assertEquals(6667, host.snapshot()["scorePermille"])
        assertTrue(host.state().fullRail)
        assertFalse(host.state().heavyBead)
    }

    // 主路径：Lift 只改档位，重珠标记沿用上一次 bead 判定保留。
    @Test
    fun `lift keeps previous heavy bead flag`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(6, 16))
        host.dispatch(RailEvent.Lift(2))
        assertTrue(host.state().heavyBead)
        assertEquals(16, host.state().bead)
    }

    // 边界：rail 12 与 bead 20 等于上界均不钳制，clamped 计数为零。
    @Test
    fun `shelfabacus7 upper bounds equal clamp neither`() {
        val host = RailHost()
        host.dispatch(RailEvent.Set(12, 20))
        assertEquals(0, host.statsSnapshot()["clampedCount"])
        assertEquals(12, host.state().rail)
        assertEquals(20, host.state().bead)
    }
}
