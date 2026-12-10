package io.legado.app.core.host.inkpalegreen5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkpalegreen5 淡绿釉状态机纯 JVM 单测。
 *
 * 判据回源 W617 §B：chalk [0.0,9.0]、wash [0.0,1.8]；
 * matte = chalk>=6.0（chalkSet 守卫）、rich = chalk*wash>=4.5（乘积，双 setter 守卫）；
 * score = 0.55*(chalk/9.0) + 0.45*(wash/1.8)；NaN 与 ±Inf 拒绝。
 * 断言按字段全等比对，改坏即红。
 */
class ChalkWashHostTest {

    // 空态：score 0.0，permille 0，事件总数 0，键序与 Model 字段一致。
    @Test
    fun `ig5 empty state score zero and keys`() {
        val host = ChalkWashHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("chalk", "wash", "matte", "rich", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Mix 正常路径（基准）：6.0/1.8，matte 真、rich 真（10.8），score 0.816667、permille 8167。
    @Test
    fun `ig5 mix normal matte rich true baseline`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Mix(6.0, 1.8))
        assertEquals(6.0, host.state().chalk, 1e-6)
        assertEquals(1.8, host.state().wash, 1e-6)
        assertTrue(host.state().matte)
        assertTrue(host.state().rich)
        assertEquals(1, host.statsSnapshot()["matteCount"])
        assertEquals(1, host.statsSnapshot()["richCount"])
        assertEquals(0.816667, host.score(), 1e-6)
        assertEquals(8167, host.snapshot()["scorePermille"])
    }

    // Add 正常路径：chalk 加增量。
    @Test
    fun `ig5 add normal increases chalk`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Mix(3.0, 0.9))
        host.dispatch(ChalkWashEvent.Add(2.0))
        assertEquals(5.0, host.state().chalk, 1e-6)
        assertEquals(0.9, host.state().wash, 1e-6)
    }

    // Thin 正常路径：wash 加增量。
    @Test
    fun `ig5 thin normal increases wash`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Mix(3.0, 0.9))
        host.dispatch(ChalkWashEvent.Thin(0.4))
        assertEquals(3.0, host.state().chalk, 1e-6)
        assertEquals(1.3, host.state().wash, 1e-6)
    }

    // 拒绝：chalk 为 NaN，状态与计数不动。
    @Test
    fun `ig5 reject nan chalk`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Mix(Double.NaN, 1.0))
        assertEquals(0.0, host.state().chalk, 1e-6)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：wash 为 +Inf。
    @Test
    fun `ig5 reject positive inf wash`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Mix(1.0, Double.POSITIVE_INFINITY))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0.0, host.state().wash, 1e-6)
    }

    // 钳制上界：chalk 钳 9.0、wash 钳 1.8，各计 clamped。
    @Test
    fun `ig5 clamp upper bounds`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Add(20.0))
        host.dispatch(ChalkWashEvent.Thin(20.0))
        assertEquals(9.0, host.state().chalk, 1e-6)
        assertEquals(1.8, host.state().wash, 1e-6)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：负增量把两字段都钳回 0.0。
    @Test
    fun `ig5 clamp lower bounds`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Mix(9.0, 1.8))
        host.dispatch(ChalkWashEvent.Add(-20.0))
        host.dispatch(ChalkWashEvent.Thin(-20.0))
        assertEquals(0.0, host.state().chalk, 1e-6)
        assertEquals(0.0, host.state().wash, 1e-6)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：空态 Add(0.0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `ig5 idempotent zero delta add`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Add(0.0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // matte 置真：chalk 6.0、wash 0.0，matte 真、rich 假（0），matteCount +1。
    @Test
    fun `ig5 matte flag set true`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Mix(6.0, 0.0))
        assertTrue(host.state().matte)
        assertFalse(host.state().rich)
        assertEquals(1, host.statsSnapshot()["matteCount"])
    }

    // rich 乘积正面：5.0*1.0=5.0>=4.5 真，matte 假（5<6），richCount +1。
    @Test
    fun `ig5 rich product true`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Mix(5.0, 1.0))
        assertTrue(host.state().rich)
        assertFalse(host.state().matte)
        assertEquals(1, host.statsSnapshot()["richCount"])
    }

    // rich 乘积反面：3.0*1.0=3.0<4.5 假。
    @Test
    fun `ig5 rich product false`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Mix(3.0, 1.0))
        assertFalse(host.state().rich)
    }

    // 两个 flag 回落：满值再 Mix(0.0,0.0)，matte/rich 全部归 false。
    @Test
    fun `ig5 flags fall back after drop`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Mix(9.0, 1.8))
        assertTrue(host.state().matte)
        assertTrue(host.state().rich)
        host.dispatch(ChalkWashEvent.Mix(0.0, 0.0))
        assertFalse(host.state().matte)
        assertFalse(host.state().rich)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `ig5 invariant event total equals breakdown`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Mix(6.0, 1.8))
        host.dispatch(ChalkWashEvent.Add(0.0))
        host.dispatch(ChalkWashEvent.Mix(Double.NaN, 1.0))
        host.dispatch(ChalkWashEvent.Thin(0.3))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：置高后 Reset，回到全零全 false，两个 flag 一并清零。
    @Test
    fun `ig5 reset restores empty and clears flags`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Mix(9.0, 1.8))
        host.dispatch(ChalkWashEvent.Reset)
        assertEquals(ChalkWashModel(0.0, 0.0, false, false), host.state())
        assertFalse(host.state().matte)
        assertFalse(host.state().rich)
    }

    // 空态 Reset 算幂等。
    @Test
    fun `ig5 reset on empty is idempotent`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 基准续：Mix(6.0,1.8) 再 Add(6.0)，chalk 钳 9.0，score 1.0、permille 10000。
    @Test
    fun `ig5 add after mix clamps chalk baseline`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Mix(6.0, 1.8))
        host.dispatch(ChalkWashEvent.Add(6.0))
        assertEquals(9.0, host.state().chalk, 1e-6)
        assertEquals(1.8, host.state().wash, 1e-6)
        assertEquals(1.0, host.score(), 1e-6)
        assertEquals(10000, host.snapshot()["scorePermille"])
    }

    // 连续多事件终态：2.0/0.6 → Add4.0 → Thin0.6 = 6.0/1.2，matte 真、rich 真。
    @Test
    fun `ig5 multi event final score and snapshot`() {
        val host = ChalkWashHost()
        host.dispatch(ChalkWashEvent.Mix(2.0, 0.6))
        host.dispatch(ChalkWashEvent.Add(4.0))
        host.dispatch(ChalkWashEvent.Thin(0.6))
        assertEquals(6.0, host.state().chalk, 1e-6)
        assertEquals(1.2, host.state().wash, 1e-6)
        assertTrue(host.state().matte)
        assertTrue(host.state().rich)
        assertEquals(0.666667, host.score(), 1e-6)
        assertEquals(6667, host.snapshot()["scorePermille"])
    }
}
