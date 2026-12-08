package io.legado.app.core.host.shelfabacus8

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfabacus8 算板负载状态机纯 JVM 单测。
 *
 * 判据回源 W616 §A：rail [0,14]、bead [0,22]；fullRail = rail>=11；
 * heavyBead = bead>=18；loaded = rail>=9 且 bead>=14（组合条件）；
 * score = 0.45*(rail/14.0) + 0.55*(bead/22.0)。
 * 断言按字段全等比对，改坏即红；Double 断言带 delta 1e-6，permille 精确相等。
 */
class BeadLoadHostTest {

    // 空态：score 0.0，permille 0，统计全零。
    @Test
    fun `shelfabacus8 empty state score zero and permille zero`() {
        val host = BeadLoadHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：rail, bead, fullRail, heavyBead, loaded, scorePermille。
    @Test
    fun `shelfabacus8 snapshot keys match model field order`() {
        val host = BeadLoadHost()
        assertEquals(
            listOf("rail", "bead", "fullRail", "heavyBead", "loaded", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Set 正常路径：6/10 接受，无钳制，success 1。
    @Test
    fun `shelfabacus8 set normal accepted without clamp`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(6, 10))
        assertEquals(6, host.state().rail)
        assertEquals(10, host.state().bead)
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
        assertFalse(host.state().loaded)
    }

    // Slide 正常路径：珠数增量。
    @Test
    fun `shelfabacus8 slide normal increases bead`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(6, 10))
        host.dispatch(BeadLoadEvent.Slide(4))
        assertEquals(14, host.state().bead)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // Lift 正常路径：档位增量。
    @Test
    fun `shelfabacus8 lift normal increases rail`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(6, 10))
        host.dispatch(BeadLoadEvent.Lift(2))
        assertEquals(8, host.state().rail)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Set 负 rail 或负 bead，两条均被挡回，状态不动。
    @Test
    fun `shelfabacus8 reject set negative rail and bead`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(-1, 10))
        host.dispatch(BeadLoadEvent.Set(6, -1))
        assertEquals(0, host.state().rail)
        assertEquals(0, host.state().bead)
        assertEquals(2, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 钳制上界：bead 10 + 20 钳到 22，heavyBead 置真，clamped 1。
    @Test
    fun `shelfabacus8 clamp upper bead on slide`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(6, 10))
        host.dispatch(BeadLoadEvent.Slide(20))
        assertEquals(22, host.state().bead)
        assertTrue(host.state().heavyBead)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(1, host.statsSnapshot()["heavyBeadCount"])
    }

    // 钳制下界：负 delta 合法，rail 6 - 10 钳到 0。
    @Test
    fun `shelfabacus8 clamp lower rail on lift negative delta`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(6, 5))
        host.dispatch(BeadLoadEvent.Lift(-10))
        assertEquals(0, host.state().rail)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Slide(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `shelfabacus8 idempotent slide zero delta`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Slide(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 幂等：Set 与当前规格完全相等。
    @Test
    fun `shelfabacus8 idempotent set equal current`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(6, 10))
        host.dispatch(BeadLoadEvent.Set(6, 10))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // 单体 flag 置真：rail 11 置 fullRail，bead 0 不满足重珠。
    @Test
    fun `shelfabacus8 flag set full rail true`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(11, 0))
        assertTrue(host.state().fullRail)
        assertFalse(host.state().heavyBead)
        assertEquals(1, host.statsSnapshot()["fullRailCount"])
    }

    // 组合正面：rail 9、bead 14 双双达标，loaded=true；fullRail/heavyBead 仍为 false。
    @Test
    fun `shelfabacus8 combined loaded true when both meet`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(9, 14))
        assertTrue(host.state().loaded)
        assertFalse(host.state().fullRail)
        assertFalse(host.state().heavyBead)
        assertEquals(1, host.statsSnapshot()["loadedCount"])
        assertEquals(0.639286, host.score(), 1e-6)
        assertEquals(6393, host.snapshot()["scorePermille"])
    }

    // 组合反面：rail 达标但 bead 不达标，loaded=false；fullRail 单体仍为真。
    @Test
    fun `shelfabacus8 combined loaded false when rail meets bead short`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(11, 10))
        assertTrue(host.state().fullRail)
        assertFalse(host.state().loaded)
        assertFalse(host.state().heavyBead)
        assertEquals(0, host.statsSnapshot()["loadedCount"])
    }

    // flag 回落：低 rail 低 bead 后三个 flag 全归 false。
    @Test
    fun `shelfabacus8 flag fallback low rail low bead clears flags`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(14, 22))
        host.dispatch(BeadLoadEvent.Set(3, 5))
        assertFalse(host.state().fullRail)
        assertFalse(host.state().heavyBead)
        assertFalse(host.state().loaded)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `shelfabacus8 invariant event total equals breakdown`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(6, 10))
        host.dispatch(BeadLoadEvent.Slide(2))
        host.dispatch(BeadLoadEvent.Lift(-5))
        host.dispatch(BeadLoadEvent.Slide(0))
        host.dispatch(BeadLoadEvent.Set(-1, 0))
        host.dispatch(BeadLoadEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：回到全零全 false，三个 flag 一并清零。
    @Test
    fun `shelfabacus8 reset restores empty and clears all flags`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(14, 22))
        host.dispatch(BeadLoadEvent.Reset)
        assertEquals(BeadLoadModel(0, 0, false, false, false), host.state())
        assertEquals(0, host.snapshot()["fullRail"])
        assertEquals(0, host.snapshot()["heavyBead"])
        assertEquals(0, host.snapshot()["loaded"])
    }

    // 空态 Reset 算幂等。
    @Test
    fun `shelfabacus8 reset on empty is idempotent`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：Set(9,14) → Lift(6)，rail 钳 14，fullRail/loaded=true，score 0.8 / 8000。
    @Test
    fun `shelfabacus8 multi event final score and snapshot`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(9, 14))
        host.dispatch(BeadLoadEvent.Lift(6))
        assertEquals(14, host.state().rail)
        assertEquals(14, host.state().bead)
        assertTrue(host.state().fullRail)
        assertTrue(host.state().loaded)
        assertFalse(host.state().heavyBead)
        assertEquals(0.8, host.score(), 1e-6)
        assertEquals(8000, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 主路径：Slide 只改珠数，组合 loaded 按旧档位与新珠数共同回读。
    @Test
    fun `slide recomputes loaded with old rail and new bead`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(9, 10))
        assertFalse(host.state().loaded)
        host.dispatch(BeadLoadEvent.Slide(4))
        assertEquals(14, host.state().bead)
        assertTrue(host.state().loaded)
    }

    // 边界：rail 14 与 bead 22 等于上界均不钳制，clamped 计数为零。
    @Test
    fun `shelfabacus8 upper bounds equal clamp neither`() {
        val host = BeadLoadHost()
        host.dispatch(BeadLoadEvent.Set(14, 22))
        assertEquals(0, host.statsSnapshot()["clampedCount"])
        assertEquals(14, host.state().rail)
        assertEquals(22, host.state().bead)
    }
}
