package io.legado.app.core.host.shelfmeniscus3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfmeniscus3 液面弯度状态机纯 JVM 单测。
 *
 * 判据回源 W612 §A：rim [0,200]、bow [0,64]；sharp = rim>=150；
 * bowed = bow>=48；score = 0.55*(rim/200) + 0.45*(bow/64)。
 * 断言按字段全等比对，改坏即红。
 */
class RimHostTest {

    // 空态：score 0.0，permille 0，事件总数 0。
    @Test
    fun `rim3 empty state score zero`() {
        val host = RimHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：rim, bow, sharp, bowed, scorePermille。
    @Test
    fun `rim3 snapshot keys match model field order`() {
        val host = RimHost()
        assertEquals(
            listOf("rim", "bow", "sharp", "bowed", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Seat 正常路径：120/30 接受，无钳制，success 1。
    @Test
    fun `rim3 seat normal accepted without clamp`() {
        val host = RimHost()
        host.dispatch(RimEvent.Seat(120, 30))
        assertEquals(120, host.state().rim)
        assertEquals(30, host.state().bow)
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
    }

    // File 正常路径：rim 加增量。
    @Test
    fun `rim3 file normal increases rim`() {
        val host = RimHost()
        host.dispatch(RimEvent.Seat(60, 20))
        host.dispatch(RimEvent.File(40))
        assertEquals(100, host.state().rim)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // Depress 正常路径：bow 加增量。
    @Test
    fun `rim3 depress normal increases bow`() {
        val host = RimHost()
        host.dispatch(RimEvent.Seat(60, 20))
        host.dispatch(RimEvent.Depress(20))
        assertEquals(40, host.state().bow)
    }

    // 拒绝：Seat 负 rim，状态与计数不动。
    @Test
    fun `rim3 reject negative rim`() {
        val host = RimHost()
        host.dispatch(RimEvent.Seat(-1, 10))
        assertEquals(0, host.state().rim)
        assertEquals(0, host.state().bow)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Seat 负 bow。
    @Test
    fun `rim3 reject negative bow`() {
        val host = RimHost()
        host.dispatch(RimEvent.Seat(10, -1))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // 钳制上界：rim 钳 200，bow 钳 64，两次各计 clamped。
    @Test
    fun `rim3 clamp upper both fields`() {
        val host = RimHost()
        host.dispatch(RimEvent.Seat(0, 0))
        host.dispatch(RimEvent.File(300))
        host.dispatch(RimEvent.Depress(100))
        assertEquals(200, host.state().rim)
        assertEquals(64, host.state().bow)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：rim 钳 0，bow 钳 0。
    @Test
    fun `rim3 clamp lower both fields`() {
        val host = RimHost()
        host.dispatch(RimEvent.Seat(100, 30))
        host.dispatch(RimEvent.File(-200))
        host.dispatch(RimEvent.Depress(-100))
        assertEquals(0, host.state().rim)
        assertEquals(0, host.state().bow)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：File(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `rim3 idempotent file zero delta`() {
        val host = RimHost()
        host.dispatch(RimEvent.File(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 幂等：Seat 与当前规格完全相等。
    @Test
    fun `rim3 idempotent seat equal current`() {
        val host = RimHost()
        host.dispatch(RimEvent.Seat(120, 30))
        host.dispatch(RimEvent.Seat(120, 30))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // flag 置真：rim>=150 且 bow>=48，两 flag 计数各 +1。
    @Test
    fun `rim3 flag set sharp and bowed`() {
        val host = RimHost()
        host.dispatch(RimEvent.Seat(150, 48))
        assertTrue(host.state().sharp)
        assertTrue(host.state().bowed)
        assertEquals(1, host.statsSnapshot()["sharpCount"])
        assertEquals(1, host.statsSnapshot()["bowedCount"])
        assertEquals(0.75, host.score(), 1e-6)
        assertEquals(7500, host.snapshot()["scorePermille"])
    }

    // flag 回落：低 rim 低 bow 后两 flag 归 false。
    @Test
    fun `rim3 flag fallback both false`() {
        val host = RimHost()
        host.dispatch(RimEvent.Seat(200, 64))
        host.dispatch(RimEvent.Seat(100, 10))
        assertFalse(host.state().sharp)
        assertFalse(host.state().bowed)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `rim3 invariant event total equals breakdown`() {
        val host = RimHost()
        host.dispatch(RimEvent.Seat(120, 30))
        host.dispatch(RimEvent.File(0))
        host.dispatch(RimEvent.Seat(-1, 5))
        host.dispatch(RimEvent.Depress(10))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：回到全零全 false。
    @Test
    fun `rim3 reset restores empty state`() {
        val host = RimHost()
        host.dispatch(RimEvent.Seat(150, 48))
        host.dispatch(RimEvent.Reset)
        assertEquals(RimModel(0, 0, false, false), host.state())
    }

    // Reset 后 flag 清零：置真再 Reset，两 flag 归 false。
    @Test
    fun `rim3 reset clears flags`() {
        val host = RimHost()
        host.dispatch(RimEvent.Seat(200, 64))
        host.dispatch(RimEvent.Reset)
        assertFalse(host.state().sharp)
        assertFalse(host.state().bowed)
    }

    // 空态 Reset 算幂等。
    @Test
    fun `rim3 reset on empty is idempotent`() {
        val host = RimHost()
        host.dispatch(RimEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：100/32 → File20 → Depress16 = 120/48。
    @Test
    fun `rim3 multi event final score and snapshot`() {
        val host = RimHost()
        host.dispatch(RimEvent.Seat(100, 32))
        host.dispatch(RimEvent.File(20))
        host.dispatch(RimEvent.Depress(16))
        assertEquals(120, host.state().rim)
        assertEquals(48, host.state().bow)
        assertFalse(host.state().sharp)
        assertTrue(host.state().bowed)
        assertEquals(0.6675, host.score(), 1e-6)
        assertEquals(6675, host.snapshot()["scorePermille"])
    }
}
