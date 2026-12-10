package io.legado.app.core.host.inkverdigris5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkverdigris5 铜绿釉状态机纯 JVM 单测。
 *
 * 判据回源 W611 §B：patina [0.0,6.0]、acid [0.0,3.0]；crusted = patina >= 4.5；
 * etched = acid >= 2.0；score = 0.5*(patina/6.0) + 0.5*(acid/3.0)；
 * 任一 Double 入参 !isFinite() 拒绝；delta 可为负，不拒绝只钳制。
 * 断言按字段全等比对，改坏即红。
 */
class VerdigrisHostTest {

    // 空态：score 0.0，permille 0，统计全零。
    @Test
    fun `verdigris empty state score zero and permille zero`() {
        val host = VerdigrisHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：patina, acid, crusted, etched, scorePermille。
    @Test
    fun `verdigris snapshot keys match model field order`() {
        val host = VerdigrisHost()
        assertEquals(
            listOf("patina", "acid", "crusted", "etched", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Coat 正常路径：4.5/1.0 接受，crusted 置真，score 0.541667 / 5417。
    @Test
    fun `verdigris coat normal accepted without clamp`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Coat(4.5, 1.0))
        assertEquals(4.5, host.state().patina, 1e-6)
        assertEquals(1.0, host.state().acid, 1e-6)
        assertTrue(host.state().crusted)
        assertFalse(host.state().etched)
        assertEquals(0.541667, host.score(), 1e-6)
        assertEquals(5417, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // Drip 正常路径：铜绿厚度加成。
    @Test
    fun `verdigris drip normal increases patina`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Coat(1.0, 0.5))
        host.dispatch(VerdigrisEvent.Drip(2.0))
        assertEquals(3.0, host.state().patina, 1e-6)
    }

    // Wash 正常路径：酸度加成。
    @Test
    fun `verdigris wash normal increases acid`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Coat(1.0, 0.5))
        host.dispatch(VerdigrisEvent.Wash(1.0))
        assertEquals(1.5, host.state().acid, 1e-6)
    }

    // 拒绝：Coat 铜绿为 NaN。
    @Test
    fun `verdigris reject coat nan patina`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Coat(Double.NaN, 0.5))
        assertEquals(0.0, host.state().patina, 1e-6)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Coat 酸度为 +Infinity。
    @Test
    fun `verdigris reject coat positive infinity acid`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Coat(1.0, Double.POSITIVE_INFINITY))
        assertEquals(0.0, host.state().acid, 1e-6)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // 拒绝：Drip 增量为 NaN。
    @Test
    fun `verdigris reject drip non finite delta`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Drip(Double.NaN))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertFalse(host.state().crusted)
    }

    // 拒绝：Wash 增量为 -Infinity。
    @Test
    fun `verdigris reject wash negative infinity delta`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Wash(Double.NEGATIVE_INFINITY))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertFalse(host.state().etched)
    }

    // 钳制上界：Coat(8.0,1.0)，patina 钳 6.0，crusted 置真，clamped 1。
    @Test
    fun `verdigris clamp upper patina`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Coat(8.0, 1.0))
        assertEquals(6.0, host.state().patina, 1e-6)
        assertTrue(host.state().crusted)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制上界：Coat(4.5,1.0) 后 Wash(5.0)，acid 钳 3.0，etched 置真。
    @Test
    fun `verdigris clamp upper acid wash`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Coat(4.5, 1.0))
        host.dispatch(VerdigrisEvent.Wash(5.0))
        assertEquals(3.0, host.state().acid, 1e-6)
        assertTrue(host.state().etched)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(0.875, host.score(), 1e-6)
        assertEquals(8750, host.snapshot()["scorePermille"])
    }

    // 钳制下界：负增量把两项都拖到 0.0，clamped 2。
    @Test
    fun `verdigris clamp lower both by negative delta`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Coat(1.0, 1.0))
        host.dispatch(VerdigrisEvent.Drip(-2.0))
        host.dispatch(VerdigrisEvent.Wash(-3.0))
        assertEquals(0.0, host.state().patina, 1e-6)
        assertEquals(0.0, host.state().acid, 1e-6)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Drip(0.0) 与重复 Coat 均不改状态，success 不加。
    @Test
    fun `verdigris idempotent zero drip and equal coat`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Coat(4.5, 1.0))
        host.dispatch(VerdigrisEvent.Drip(0.0))
        host.dispatch(VerdigrisEvent.Coat(4.5, 1.0))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(2, host.statsSnapshot()["idempotentCount"])
    }

    // flag 置真：4.5/2.0 同时置 crusted 与 etched，两计数各 +1。
    @Test
    fun `verdigris flag set crusted and etched`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Coat(4.5, 2.0))
        assertTrue(host.state().crusted)
        assertTrue(host.state().etched)
        assertEquals(1, host.statsSnapshot()["crustedCount"])
        assertEquals(1, host.statsSnapshot()["etchedCount"])
        assertEquals(0.708333, host.score(), 1e-6)
        assertEquals(7083, host.snapshot()["scorePermille"])
    }

    // flag 回落：低 patina 低 acid 后两 flag 归 false。
    @Test
    fun `verdigris flag fallback both false`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Coat(4.5, 2.0))
        host.dispatch(VerdigrisEvent.Coat(1.0, 0.2))
        assertFalse(host.state().crusted)
        assertFalse(host.state().etched)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `verdigris invariant event total equals breakdown`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Coat(4.5, 1.0))
        host.dispatch(VerdigrisEvent.Drip(1.0))
        host.dispatch(VerdigrisEvent.Wash(Double.NaN))
        host.dispatch(VerdigrisEvent.Drip(0.0))
        host.dispatch(VerdigrisEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：回到全零全 false，flag 一并清零；空态再 Reset 算幂等。
    @Test
    fun `verdigris reset restores empty and clears flags`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Coat(4.5, 2.0))
        host.dispatch(VerdigrisEvent.Reset)
        assertEquals(VerdigrisModel(0.0, 0.0, false, false), host.state())
        assertEquals(0, host.snapshot()["crusted"])
        assertEquals(0, host.snapshot()["etched"])
        host.dispatch(VerdigrisEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // 连续多事件终态：2.0/0.5 → Drip2.5 → Wash1.0 = 4.5/1.5，score 0.625 / 6250。
    @Test
    fun `verdigris multi event final score and snapshot`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Coat(2.0, 0.5))
        host.dispatch(VerdigrisEvent.Drip(2.5))
        host.dispatch(VerdigrisEvent.Wash(1.0))
        assertEquals(4.5, host.state().patina, 1e-6)
        assertEquals(1.5, host.state().acid, 1e-6)
        assertTrue(host.state().crusted)
        assertFalse(host.state().etched)
        assertEquals(0.625, host.score(), 1e-6)
        assertEquals(6250, host.snapshot()["scorePermille"])
    }

    // 上界等号：patina 6.0 / acid 3.0 直接放行，不计钳制。
    @Test
    fun `verdigris upper bound equality stays plain`() {
        val host = VerdigrisHost()
        host.dispatch(VerdigrisEvent.Coat(6.0, 3.0))
        assertEquals(6.0, host.state().patina, 1e-6)
        assertEquals(3.0, host.state().acid, 1e-6)
        assertEquals(0, host.statsSnapshot()["clampedCount"])
    }
}
