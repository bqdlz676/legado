package io.legado.app.core.host.shelfmeniscus2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfmeniscus2 弯月面液位校准状态机纯 JVM 单测。
 *
 * 判据回源 W609 §A：edge [0,240]、depth [0,96]；ragged = edge>180；
 * brimming = depth>=80；score = 0.4*(edge/240) + 0.6*(depth/96)。
 * 断言按字段全等比对，改坏即红。
 */
class MeniscusHostTest {

    // 空态：score 0.0，permille 0，统计全零。
    @Test
    fun `meniscus empty state score zero`() {
        val host = MeniscusHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：edge, depth, ragged, brimming, scorePermille。
    @Test
    fun `meniscus snapshot keys match model field order`() {
        val host = MeniscusHost()
        assertEquals(
            listOf("edge", "depth", "ragged", "brimming", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Adjust 正常路径：120/60 接受，无钳制，success 1。
    @Test
    fun `adjust normal accepted without clamp`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Adjust(120, 60))
        assertEquals(120, host.state().edge)
        assertEquals(60, host.state().depth)
        assertEquals(0.575, host.score(), 1e-6)
        assertEquals(5750, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
    }

    // Raise 正常路径：深度只增。
    @Test
    fun `raise normal increases depth`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Adjust(60, 40))
        host.dispatch(MeniscusEvent.Raise(20))
        assertEquals(60, host.state().depth)
        // Raise 合规跃迁为一次 success（主件 Host.kt:115-121），加 Adjust 共 2。
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // Trim 正常路径：深度只减。
    @Test
    fun `trim normal decreases depth`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Adjust(60, 60))
        host.dispatch(MeniscusEvent.Trim(20))
        assertEquals(40, host.state().depth)
    }

    // Reset 复原：回到全零全 false。
    @Test
    fun `meniscus reset restores empty state`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Adjust(120, 60))
        host.dispatch(MeniscusEvent.Reset)
        assertEquals(MeniscusModel(0, 0, false, false), host.state())
    }

    // 拒绝：Adjust 负 edge。
    @Test
    fun `reject negative adjust`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Adjust(-1, 10))
        assertEquals(0, host.state().edge)
        assertEquals(0, host.state().depth)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Raise 负 delta。
    @Test
    fun `reject negative raise`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Raise(-1))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // 拒绝：Trim 负 delta。
    @Test
    fun `reject negative trim`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Trim(-1))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertFalse(host.state().brimming)
    }

    // 钳制上界：depth+delta>96 钳到 96，clamped 1。
    @Test
    fun `clamp upper depth`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Adjust(120, 60))
        host.dispatch(MeniscusEvent.Raise(48))
        assertEquals(96, host.state().depth)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(0.8, host.score(), 1e-6)
        assertEquals(8000, host.snapshot()["scorePermille"])
    }

    // 钳制下界：depth-delta<0 钳到 0。
    @Test
    fun `clamp lower depth`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Adjust(60, 10))
        host.dispatch(MeniscusEvent.Trim(100))
        assertEquals(0, host.state().depth)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertEquals(1000, host.snapshot()["scorePermille"])
    }

    // 幂等：Raise(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `idempotent raise zero`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Raise(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 幂等：Adjust 与当前规格完全相等。
    @Test
    fun `idempotent adjust equal`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Adjust(120, 60))
        host.dispatch(MeniscusEvent.Adjust(120, 60))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // flag 置真：edge>180 且 depth>=80，两 flag 计数各 +1。
    @Test
    fun `flag set ragged and brimming`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Adjust(200, 90))
        assertTrue(host.state().ragged)
        assertTrue(host.state().brimming)
        assertEquals(1, host.statsSnapshot()["raggedCount"])
        assertEquals(1, host.statsSnapshot()["brimmingCount"])
    }

    // flag 回落：低 edge 低 depth 后两 flag 归 false。
    @Test
    fun `meniscus flag fallback both false`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Adjust(200, 90))
        host.dispatch(MeniscusEvent.Adjust(100, 10))
        assertFalse(host.state().ragged)
        assertFalse(host.state().brimming)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `meniscus invariant event total equals breakdown`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Adjust(120, 60))
        host.dispatch(MeniscusEvent.Raise(20))
        host.dispatch(MeniscusEvent.Trim(-5))
        host.dispatch(MeniscusEvent.Raise(0))
        host.dispatch(MeniscusEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // 空态 Reset 算幂等。
    @Test
    fun `meniscus reset on empty is idempotent`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件最终 score 与 snapshot：120/60 → Raise16 → Trim4 = 120/72。
    @Test
    fun `meniscus multi event final score and snapshot`() {
        val host = MeniscusHost()
        host.dispatch(MeniscusEvent.Adjust(120, 60))
        host.dispatch(MeniscusEvent.Raise(16))
        host.dispatch(MeniscusEvent.Trim(4))
        assertEquals(120, host.state().edge)
        assertEquals(72, host.state().depth)
        assertEquals(0.65, host.score(), 1e-6)
        assertEquals(6500, host.snapshot()["scorePermille"])
        assertFalse(host.state().ragged)
        assertFalse(host.state().brimming)
    }
}
