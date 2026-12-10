package io.legado.app.core.host.shelfmeniscus4

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfmeniscus4 液面边缘状态机纯 JVM 单测。
 *
 * 判据回源 W615 §A：rim [0,160]、bow [0,48]、lip [0,8]；
 * sharp = rim>=120、bowed = bow>=36、lipped = lip>=6（均可回落）；
 * score = 0.4*(rim/160.0) + 0.4*(bow/48.0) + 0.2*(lip/8.0)。
 * 断言按字段全等比对，改坏即红。
 */
class RimEdgeHostTest {

    // 空态：score 0.0，permille 0，事件总数 0，键序与 Model 字段一致。
    @Test
    fun `rim4 empty state score zero and keys`() {
        val host = RimEdgeHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("rim", "bow", "lip", "sharp", "bowed", "lipped", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Seat 正常路径：80/24/4 接受，无钳制，success 1。
    @Test
    fun `rim4 seat normal accepted without clamp`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.Seat(80, 24, 4))
        assertEquals(80, host.state().rim)
        assertEquals(24, host.state().bow)
        assertEquals(4, host.state().lip)
        assertFalse(host.state().sharp)
        assertFalse(host.state().bowed)
        assertFalse(host.state().lipped)
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
        assertEquals(0.5, host.score(), 1e-6)
        assertEquals(5000, host.snapshot()["scorePermille"])
    }

    // File 正常路径：rim 加增量。
    @Test
    fun `rim4 file normal increases rim`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.Seat(40, 20, 2))
        host.dispatch(RimEdgeEvent.File(30))
        assertEquals(70, host.state().rim)
    }

    // Depress 正常路径：bow 加增量。
    @Test
    fun `rim4 depress normal increases bow`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.Seat(40, 20, 2))
        host.dispatch(RimEdgeEvent.Depress(12))
        assertEquals(32, host.state().bow)
    }

    // Lip 正常路径：lip 加增量。
    @Test
    fun `rim4 lip normal increases lip`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.Seat(40, 20, 2))
        host.dispatch(RimEdgeEvent.Lip(3))
        assertEquals(5, host.state().lip)
    }

    // 拒绝：Seat 负 rim，状态与计数不动。
    @Test
    fun `rim4 reject negative rim`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.Seat(-1, 5, 3))
        assertEquals(0, host.state().rim)
        assertEquals(0, host.state().bow)
        assertEquals(0, host.state().lip)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Seat 负 lip。
    @Test
    fun `rim4 reject negative lip`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.Seat(4, 5, -1))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.state().lip)
    }

    // 钳制上界：rim 钳 160、bow 钳 48、lip 钳 8，三个事件各计 clamped。
    @Test
    fun `rim4 clamp upper bounds`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.File(200))
        host.dispatch(RimEdgeEvent.Depress(100))
        host.dispatch(RimEdgeEvent.Lip(20))
        assertEquals(160, host.state().rim)
        assertEquals(48, host.state().bow)
        assertEquals(8, host.state().lip)
        assertEquals(3, host.statsSnapshot()["clampedCount"])
        assertTrue(host.state().sharp)
        assertTrue(host.state().bowed)
        assertTrue(host.state().lipped)
    }

    // 钳制下界：负增量把三个字段都钳回 0。
    @Test
    fun `rim4 clamp lower bounds`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.Seat(120, 36, 6))
        host.dispatch(RimEdgeEvent.File(-200))
        host.dispatch(RimEdgeEvent.Depress(-200))
        host.dispatch(RimEdgeEvent.Lip(-200))
        assertEquals(0, host.state().rim)
        assertEquals(0, host.state().bow)
        assertEquals(0, host.state().lip)
        assertEquals(3, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：空态 File(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `rim4 idempotent zero delta file`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.File(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // sharp 置真：rim 达到 120 守卫回读为 true，sharpCount +1。
    @Test
    fun `rim4 sharp flag set true`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.Seat(120, 20, 3))
        assertTrue(host.state().sharp)
        assertEquals(1, host.statsSnapshot()["sharpCount"])
    }

    // bowed 置真：bow 达到 36 守卫回读为 true，bowedCount +1。
    @Test
    fun `rim4 bowed flag set true`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.Seat(40, 36, 3))
        assertTrue(host.state().bowed)
        assertEquals(1, host.statsSnapshot()["bowedCount"])
    }

    // lipped 置真：lip 达到 6 守卫回读为 true，lippedCount +1。
    @Test
    fun `rim4 lipped flag set true`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.Seat(40, 20, 6))
        assertTrue(host.state().lipped)
        assertEquals(1, host.statsSnapshot()["lippedCount"])
    }

    // 三个 flag 回落：高规格再 Seat 归零，三个 flag 全部归 false。
    @Test
    fun `rim4 all flags fall back after drop`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.Seat(160, 48, 8))
        assertTrue(host.state().sharp)
        assertTrue(host.state().bowed)
        assertTrue(host.state().lipped)
        host.dispatch(RimEdgeEvent.Seat(0, 0, 0))
        assertFalse(host.state().sharp)
        assertFalse(host.state().bowed)
        assertFalse(host.state().lipped)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `rim4 invariant event total equals breakdown`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.Seat(80, 24, 4))
        host.dispatch(RimEdgeEvent.File(0))
        host.dispatch(RimEdgeEvent.Seat(-1, 5, 3))
        host.dispatch(RimEdgeEvent.Depress(4))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：置高后 Reset，回到全零全 false，三个 flag 一并清零。
    @Test
    fun `rim4 reset restores empty and clears flags`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.Seat(160, 48, 8))
        host.dispatch(RimEdgeEvent.Reset)
        assertEquals(RimEdgeModel(0, 0, 0, false, false, false), host.state())
        assertFalse(host.state().sharp)
        assertFalse(host.state().bowed)
        assertFalse(host.state().lipped)
    }

    // 空态 Reset 算幂等。
    @Test
    fun `rim4 reset on empty is idempotent`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：40/20/2 → File40 → Depress16 → Lip4 = 80/36/6。
    @Test
    fun `rim4 multi event final score and snapshot`() {
        val host = RimEdgeHost()
        host.dispatch(RimEdgeEvent.Seat(40, 20, 2))
        host.dispatch(RimEdgeEvent.File(40))
        host.dispatch(RimEdgeEvent.Depress(16))
        host.dispatch(RimEdgeEvent.Lip(4))
        assertEquals(80, host.state().rim)
        assertEquals(36, host.state().bow)
        assertEquals(6, host.state().lip)
        assertFalse(host.state().sharp)
        assertTrue(host.state().bowed)
        assertTrue(host.state().lipped)
        assertEquals(0.65, host.score(), 1e-6)
        assertEquals(6500, host.snapshot()["scorePermille"])
    }
}
