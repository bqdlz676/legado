package io.legado.app.core.host.inkpalegreen4

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkpalegreen4 淡绿釉状态机纯 JVM 单测。
 *
 * 判据回源 W615 §B：chalk [0.0,10.0]、wash [0.0,2.0]、tint [0.0,1.0]；
 * matte = chalk>=7.5、fluid = wash>=1.5、tinted = tint>=0.6（均可回落）；
 * score = 0.5*(chalk/10.0) + 0.3*(wash/2.0) + 0.2*tint；
 * 任一 Double 入参 !isFinite()（NaN/±Inf）拒绝。断言按字段全等比对，改坏即红。
 */
class ChalkTintHostTest {

    // 空态：score 0.0，permille 0，事件总数 0，键序与 Model 字段一致。
    @Test
    fun `chalk4 empty state score zero and keys`() {
        val host = ChalkTintHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("chalk", "wash", "tint", "matte", "fluid", "tinted", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Blend 正常路径：7.5/1.0/0.5，matte 真、fluid/tinted 假，score 0.625，permille 6250。
    @Test
    fun `chalk4 blend normal accepted without clamp`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Blend(7.5, 1.0, 0.5))
        assertEquals(7.5, host.state().chalk, 1e-6)
        assertEquals(1.0, host.state().wash, 1e-6)
        assertEquals(0.5, host.state().tint, 1e-6)
        assertTrue(host.state().matte)
        assertFalse(host.state().fluid)
        assertFalse(host.state().tinted)
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
        assertEquals(0.625, host.score(), 1e-6)
        assertEquals(6250, host.snapshot()["scorePermille"])
    }

    // Add 正常路径：chalk 加增量。
    @Test
    fun `chalk4 add normal increases chalk`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Blend(3.0, 0.5, 0.2))
        host.dispatch(ChalkTintEvent.Add(2.0))
        assertEquals(5.0, host.state().chalk, 1e-6)
    }

    // Thin 正常路径：wash 加增量。
    @Test
    fun `chalk4 thin normal increases wash`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Blend(3.0, 0.5, 0.2))
        host.dispatch(ChalkTintEvent.Thin(0.5))
        assertEquals(1.0, host.state().wash, 1e-6)
    }

    // Tone 正常路径：tint 加增量。
    @Test
    fun `chalk4 tone normal increases tint`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Blend(3.0, 0.5, 0.2))
        host.dispatch(ChalkTintEvent.Tone(0.3))
        assertEquals(0.5, host.state().tint, 1e-6)
    }

    // 拒绝：Add 入参 NaN，状态与其余计数不动。
    @Test
    fun `chalk4 reject nan delta`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Add(Double.NaN))
        assertEquals(0.0, host.state().chalk, 1e-6)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Thin 入参 +Infinity。
    @Test
    fun `chalk4 reject positive infinity delta`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Thin(Double.POSITIVE_INFINITY))
        assertEquals(0.0, host.state().wash, 1e-6)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
    }

    // 钳制上界：chalk 钳 10.0、wash 钳 2.0、tint 钳 1.0，三个事件各计 clamped。
    @Test
    fun `chalk4 clamp upper bounds`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Add(20.0))
        host.dispatch(ChalkTintEvent.Thin(5.0))
        host.dispatch(ChalkTintEvent.Tone(5.0))
        assertEquals(10.0, host.state().chalk, 1e-6)
        assertEquals(2.0, host.state().wash, 1e-6)
        assertEquals(1.0, host.state().tint, 1e-6)
        assertEquals(3, host.statsSnapshot()["clampedCount"])
        assertTrue(host.state().matte)
        assertTrue(host.state().fluid)
        assertTrue(host.state().tinted)
    }

    // 钳制下界：负增量把三个字段都钳回 0.0。
    @Test
    fun `chalk4 clamp lower bounds`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Blend(7.5, 1.5, 0.6))
        host.dispatch(ChalkTintEvent.Add(-20.0))
        host.dispatch(ChalkTintEvent.Thin(-20.0))
        host.dispatch(ChalkTintEvent.Tone(-20.0))
        assertEquals(0.0, host.state().chalk, 1e-6)
        assertEquals(0.0, host.state().wash, 1e-6)
        assertEquals(0.0, host.state().tint, 1e-6)
        assertEquals(3, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：空态 Add(0.0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `chalk4 idempotent zero delta add`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Add(0.0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // matte 置真：chalk 达到 7.5 守卫回读为 true，matteCount +1。
    @Test
    fun `chalk4 matte flag set true`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Blend(7.5, 0.5, 0.2))
        assertTrue(host.state().matte)
        assertEquals(1, host.statsSnapshot()["matteCount"])
    }

    // fluid 置真：wash 达到 1.5 守卫回读为 true，fluidCount +1。
    @Test
    fun `chalk4 fluid flag set true`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Blend(3.0, 1.5, 0.2))
        assertTrue(host.state().fluid)
        assertEquals(1, host.statsSnapshot()["fluidCount"])
    }

    // tinted 置真：tint 达到 0.6 守卫回读为 true，tintedCount +1。
    @Test
    fun `chalk4 tinted flag set true`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Blend(3.0, 0.5, 0.6))
        assertTrue(host.state().tinted)
        assertEquals(1, host.statsSnapshot()["tintedCount"])
    }

    // 三个 flag 回落：高规格再 Blend 归零，三个 flag 全部归 false。
    @Test
    fun `chalk4 all flags fall back after drop`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Blend(10.0, 2.0, 1.0))
        assertTrue(host.state().matte)
        assertTrue(host.state().fluid)
        assertTrue(host.state().tinted)
        host.dispatch(ChalkTintEvent.Blend(0.0, 0.0, 0.0))
        assertFalse(host.state().matte)
        assertFalse(host.state().fluid)
        assertFalse(host.state().tinted)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `chalk4 invariant event total equals breakdown`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Blend(7.5, 1.0, 0.5))
        host.dispatch(ChalkTintEvent.Add(0.0))
        host.dispatch(ChalkTintEvent.Add(Double.NaN))
        host.dispatch(ChalkTintEvent.Thin(0.3))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：置高后 Reset，回到全零全 false，三个 flag 一并清零。
    @Test
    fun `chalk4 reset restores empty and clears flags`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Blend(10.0, 2.0, 1.0))
        host.dispatch(ChalkTintEvent.Reset)
        assertEquals(
            ChalkTintModel(0.0, 0.0, 0.0, false, false, false),
            host.state(),
        )
        assertFalse(host.state().matte)
        assertFalse(host.state().fluid)
        assertFalse(host.state().tinted)
    }

    // 空态 Reset 算幂等。
    @Test
    fun `chalk4 reset on empty is idempotent`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：3.0/0.5/0.2 → Add4.5 → Thin1.0 → Tone0.4 = 7.5/1.5/0.6。
    @Test
    fun `chalk4 multi event final score and snapshot`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Blend(3.0, 0.5, 0.2))
        host.dispatch(ChalkTintEvent.Add(4.5))
        host.dispatch(ChalkTintEvent.Thin(1.0))
        host.dispatch(ChalkTintEvent.Tone(0.4))
        assertEquals(7.5, host.state().chalk, 1e-6)
        assertEquals(1.5, host.state().wash, 1e-6)
        assertEquals(0.6, host.state().tint, 1e-6)
        assertTrue(host.state().matte)
        assertTrue(host.state().fluid)
        assertTrue(host.state().tinted)
        assertEquals(0.72, host.score(), 1e-6)
        assertEquals(7200, host.snapshot()["scorePermille"])
    }

    // 闸门下界：三字段均低于判定线，三个 flag 全部保持 false。
    @Test
    fun `chalk4 flags below thresholds stay false`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Blend(7.499, 1.499, 0.599))
        assertFalse(host.state().matte)
        assertFalse(host.state().fluid)
        assertFalse(host.state().tinted)
    }

    // 拒绝：Tone 增量 NaN，状态不动，rejected +1。
    @Test
    fun `chalk4 reject nan tone`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Tone(Double.NaN))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0.0, host.state().tint, 1e-6)
    }

    // 拒绝：Blend 罩色入参 NaN，整组不回写，状态保持空态。
    @Test
    fun `chalk4 reject nan blend tint`() {
        val host = ChalkTintHost()
        host.dispatch(ChalkTintEvent.Blend(3.0, 0.5, Double.NaN))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0.0, host.state().chalk, 1e-6)
        assertEquals(0, host.statsSnapshot()["successCount"])
    }
}
