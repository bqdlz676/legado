package io.legado.app.core.host.shelfbaculus

import io.legado.app.core.host.shelfbaculus.BaculusEvent
import io.legado.app.core.host.shelfbaculus.ShelfbaculusHost
import io.legado.app.core.host.shelfbaculus.BaculusMark
import io.legado.app.core.host.shelfbaculus.BaculusStage
import io.legado.app.core.host.shelfbaculus.ShelfbaculusStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 撑杆状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfbaculusHostTest {

    @Test
    fun `fresh host starts empty with zero grip and not loose`() {
        val h = ShelfbaculusHost()
        assertEquals(BaculusStage.Empty, h.stage)
        assertEquals(0f, h.state.grip, 1e-6f)
        assertFalse(h.state.loose)
    }

    @Test
    fun `set rod lands ready with configured rod`() {
        val h = ShelfbaculusHost()
        h.dispatch(BaculusEvent.SetRod(700))
        assertEquals(BaculusStage.Ready, h.stage)
        assertEquals(700, h.state.spec.rodMm)
    }

    @Test
    fun `shortest rod and full sockets computes full grip`() {
        val h = ShelfbaculusHost()
        h.dispatch(BaculusEvent.SetRod(200))
        h.dispatch(BaculusEvent.SetSockets(6))
        assertEquals(1f, h.state.grip, 1e-6f)
        assertEquals(BaculusStage.Ready, h.stage)
    }

    @Test
    fun `short rod and one socket computes low grip`() {
        val h = ShelfbaculusHost()
        h.dispatch(BaculusEvent.SetRod(200))
        h.dispatch(BaculusEvent.SetSockets(1))
        assertEquals(0.5833f, h.state.grip, 1e-3f)
    }

    @Test
    fun `mid rod and three sockets computes half grip`() {
        val h = ShelfbaculusHost()
        h.dispatch(BaculusEvent.SetRod(700))
        h.dispatch(BaculusEvent.SetSockets(3))
        assertEquals(0.5f, h.state.grip, 1e-6f)
    }

    @Test
    fun `rod above nine hundred marks loose`() {
        val h = ShelfbaculusHost()
        h.dispatch(BaculusEvent.SetRod(950))
        h.dispatch(BaculusEvent.SetSockets(3))
        assertTrue(h.state.loose)
        assertEquals(1, h.stats.looseCount)
        // lastMark 记最近一条事件：后到的合规 sockets 事件覆盖 rod 的 LOOSE；loose 状态由 state.loose 回读保留。
        assertEquals(BaculusMark.PLAIN, h.lastMark)
        assertEquals(BaculusStage.Degraded, h.stage)
    }

    @Test
    fun `rod at nine hundred stays not loose`() {
        val h = ShelfbaculusHost()
        h.dispatch(BaculusEvent.SetRod(900))
        h.dispatch(BaculusEvent.SetSockets(3))
        assertFalse(h.state.loose)
        assertEquals(0, h.stats.looseCount)
    }

    @Test
    fun `rod below two hundred and above twelve hundred both clamp`() {
        val h = ShelfbaculusHost()
        h.dispatch(BaculusEvent.SetRod(120))
        assertEquals(200, h.state.spec.rodMm)
        h.dispatch(BaculusEvent.SetRod(1500))
        assertEquals(1200, h.state.spec.rodMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(BaculusStage.Degraded, h.stage)
    }

    @Test
    fun `sockets below one and above six both clamp`() {
        val h = ShelfbaculusHost()
        h.dispatch(BaculusEvent.SetRod(700))
        h.dispatch(BaculusEvent.SetSockets(0))
        assertEquals(1, h.state.spec.sockets)
        h.dispatch(BaculusEvent.SetSockets(9))
        assertEquals(6, h.state.spec.sockets)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `sockets before rod is rejected and stays empty`() {
        val h = ShelfbaculusHost()
        h.dispatch(BaculusEvent.SetSockets(3))
        assertEquals(BaculusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BaculusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same rod is idempotent and state unchanged`() {
        val h = ShelfbaculusHost()
        h.dispatch(BaculusEvent.SetRod(700))
        val before = h.state.grip
        h.dispatch(BaculusEvent.SetRod(700))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(BaculusMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.grip, 1e-6f)
        assertEquals(700, h.state.spec.rodMm)
    }

    @Test
    fun `repeated same sockets is idempotent`() {
        val h = ShelfbaculusHost()
        h.dispatch(BaculusEvent.SetRod(700))
        h.dispatch(BaculusEvent.SetSockets(3))
        h.dispatch(BaculusEvent.SetSockets(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(3, h.state.spec.sockets)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfbaculusHost()
        h.dispatch(BaculusEvent.SetRod(120))
        h.dispatch(BaculusEvent.SetSockets(9))
        h.dispatch(BaculusEvent.Reset)
        assertEquals(BaculusStage.Empty, h.stage)
        assertEquals(0, h.state.spec.rodMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfbaculusHost()
        h.dispatch(BaculusEvent.SetRod(120))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfbaculusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：杆长等于下限 200mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `rod equal lower bound clamps neither`() {
        val h = ShelfbaculusHost()
        h.dispatch(BaculusEvent.SetRod(200))
        assertEquals(200, h.state.spec.rodMm)
        assertEquals(BaculusMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：插槽数等于上限 6 不钳制，不计 clamped。
    @Test
    fun `sockets equal upper bound clamps neither`() {
        val h = ShelfbaculusHost()
        h.dispatch(BaculusEvent.SetRod(700))
        h.dispatch(BaculusEvent.SetSockets(6))
        assertEquals(6, h.state.spec.sockets)
        assertEquals(0, h.stats.clampedCount)
    }
}
