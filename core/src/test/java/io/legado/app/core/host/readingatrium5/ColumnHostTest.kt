package io.legado.app.core.host.readingatrium5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingatrium5 中庭柱网状态机纯 JVM 单测。
 *
 * 判据回源 W614 §C：columns [0,20]、span [0,12]；hall = columns >= 15（latch 不回落）；
 * airy = span >= 9（可回落）；score = 0.7*(columns/20.0) + 0.3*(span/12.0)；
 * Plan 任一 <0 拒绝；delta 可为负，不拒绝只钳制。断言按字段全等比对，改坏即红。
 */
class ColumnHostTest {

    // 空态：score 0.0，permille 0，快照键序为 columns/span/hall/airy/scorePermille。
    @Test
    fun `column empty state score permille and keys`() {
        val host = ColumnHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(
            listOf("columns", "span", "hall", "airy", "scorePermille"),
            host.snapshot().keys.toList(),
        )
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // Plan 正常路径：15/9 接受，hall 与 airy 置真，score 0.75 / 7500。
    @Test
    fun `column plan normal accepted`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(15, 9))
        assertEquals(15, host.state().columns)
        assertEquals(9, host.state().span)
        assertTrue(host.state().hall)
        assertTrue(host.state().airy)
        assertEquals(0.75, host.score(), 1e-6)
        assertEquals(7500, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["hallCount"])
        assertEquals(1, host.statsSnapshot()["airyCount"])
    }

    // Raise 正常路径：柱列数加成。
    @Test
    fun `column raise normal increases columns`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(10, 4))
        host.dispatch(ColumnEvent.Raise(3))
        assertEquals(13, host.state().columns)
    }

    // Widen 正常路径：开间跨度加成。
    @Test
    fun `column widen normal increases span`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(5, 6))
        host.dispatch(ColumnEvent.Widen(3))
        assertEquals(9, host.state().span)
    }

    // 拒绝：Plan 柱列数为负。
    @Test
    fun `column reject plan negative columns`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(-1, 5))
        assertEquals(0, host.state().columns)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Plan 开间跨度为负。
    @Test
    fun `column reject plan negative span`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(5, -1))
        assertEquals(0, host.state().span)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // 钳制上界：Plan(10,4) 后 Raise(20)，columns 钳 20，hall 置真。
    @Test
    fun `column clamp upper raise`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(10, 4))
        host.dispatch(ColumnEvent.Raise(20))
        assertEquals(20, host.state().columns)
        assertTrue(host.state().hall)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制上界：Plan(5,8) 后 Widen(10)，span 钳 12，airy 置真。
    @Test
    fun `column clamp upper widen`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(5, 8))
        host.dispatch(ColumnEvent.Widen(10))
        assertEquals(12, host.state().span)
        assertTrue(host.state().airy)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：Plan(15,9) → Plan(6,3) → Raise(-40)，columns 钳 0，hall latch 仍真，score 0.075 / 750。
    @Test
    fun `column clamp lower raise keeps hall latch`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(15, 9))
        host.dispatch(ColumnEvent.Plan(6, 3))
        host.dispatch(ColumnEvent.Raise(-40))
        assertEquals(0, host.state().columns)
        assertTrue(host.state().hall)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(0.075, host.score(), 1e-6)
        assertEquals(750, host.snapshot()["scorePermille"])
    }

    // 钳制下界：Plan(5,10) 后 Widen(-40)，span 钳 0，airy 回落 false。
    @Test
    fun `column clamp lower widen airy fallback`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(5, 10))
        host.dispatch(ColumnEvent.Widen(-40))
        assertEquals(0, host.state().span)
        assertFalse(host.state().airy)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Raise(0) 与重复 Plan 均不改状态，success 不加。
    @Test
    fun `column idempotent zero raise and equal plan`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(10, 6))
        host.dispatch(ColumnEvent.Raise(0))
        host.dispatch(ColumnEvent.Plan(10, 6))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(2, host.statsSnapshot()["idempotentCount"])
    }

    // latch 专项：Plan(15,9) 后 Plan(6,3)，hall 仍真（latch），airy 回落 false，score 0.285 / 2850。
    @Test
    fun `column latch hall holds after drop`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(15, 9))
        host.dispatch(ColumnEvent.Plan(6, 3))
        assertTrue(host.state().hall)
        assertFalse(host.state().airy)
        assertEquals(1, host.statsSnapshot()["hallCount"])
        assertEquals(0.285, host.score(), 1e-6)
        assertEquals(2850, host.snapshot()["scorePermille"])
    }

    // airy 回落：高 span 后低 span，airy 归 false。
    @Test
    fun `column airy fallback false`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(5, 10))
        host.dispatch(ColumnEvent.Plan(5, 3))
        assertFalse(host.state().airy)
    }

    // latch 跃迁只计一次：Plan(15,9) 后 Plan(20,11)，hall 已真不重复计 hallCount。
    @Test
    fun `column latch transition counts hall once`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(15, 9))
        host.dispatch(ColumnEvent.Plan(20, 11))
        assertTrue(host.state().hall)
        assertEquals(1, host.statsSnapshot()["hallCount"])
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `column invariant event total equals breakdown`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(10, 6))
        host.dispatch(ColumnEvent.Raise(0))
        host.dispatch(ColumnEvent.Plan(-1, 1))
        host.dispatch(ColumnEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：回到全零全 false，hall latch 一并清零。
    @Test
    fun `column reset restores empty clears latch`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(15, 9))
        host.dispatch(ColumnEvent.Reset)
        assertEquals(ColumnModel(0, 0, false, false), host.state())
        assertEquals(0, host.snapshot()["hall"])
        assertEquals(0, host.snapshot()["airy"])
    }

    // 空态再 Reset 算幂等。
    @Test
    fun `column empty reset idempotent`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // 连续多事件终态：10/6 → Raise5 → Widen3 = 15/9，score 0.75 / 7500。
    @Test
    fun `column multi event final score and snapshot`() {
        val host = ColumnHost()
        host.dispatch(ColumnEvent.Plan(10, 6))
        host.dispatch(ColumnEvent.Raise(5))
        host.dispatch(ColumnEvent.Widen(3))
        assertEquals(15, host.state().columns)
        assertEquals(9, host.state().span)
        assertTrue(host.state().hall)
        assertTrue(host.state().airy)
        assertEquals(0.75, host.score(), 1e-6)
        assertEquals(7500, host.snapshot()["scorePermille"])
    }
}
