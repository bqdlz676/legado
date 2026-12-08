package io.legado.app.core.host.shelfnarthex

import io.legado.app.core.host.shelfnarthex.NarthexEvent
import io.legado.app.core.host.shelfnarthex.ShelfnarthexHost
import io.legado.app.core.host.shelfnarthex.ShelfnarthexMark
import io.legado.app.core.host.shelfnarthex.ShelfnarthexStage
import io.legado.app.core.host.shelfnarthex.ShelfnarthexStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 前廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfnarthexHostTest {

    @Test
    fun `fresh host starts empty with zero throughput and not congested`() {
        val h = ShelfnarthexHost()
        assertEquals(ShelfnarthexStage.Empty, h.stage)
        assertEquals(0f, h.state.throughput, 1e-6f)
        assertFalse(h.state.congested)
    }

    @Test
    fun `set doors lands ready with configured doors`() {
        val h = ShelfnarthexHost()
        h.dispatch(NarthexEvent.SetDoors(3))
        assertEquals(ShelfnarthexStage.Ready, h.stage)
        assertEquals(3, h.state.spec.doors)
    }

    @Test
    fun `six doors and three thousand millimetres computes full throughput`() {
        val h = ShelfnarthexHost()
        h.dispatch(NarthexEvent.SetDoors(6))
        h.dispatch(NarthexEvent.SetPorch(3000))
        assertEquals(1f, h.state.throughput, 1e-6f)
        assertFalse(h.state.congested)
    }

    @Test
    fun `one door and six hundred millimetres computes low throughput`() {
        val h = ShelfnarthexHost()
        h.dispatch(NarthexEvent.SetDoors(1))
        h.dispatch(NarthexEvent.SetPorch(600))
        assertEquals(0.1833f, h.state.throughput, 1e-3f)
    }

    @Test
    fun `three doors and eighteen hundred millimetres computes half throughput`() {
        val h = ShelfnarthexHost()
        h.dispatch(NarthexEvent.SetDoors(3))
        h.dispatch(NarthexEvent.SetPorch(1800))
        assertEquals(0.55f, h.state.throughput, 1e-4f)
    }

    @Test
    fun `porch eight hundred marks congested and counts`() {
        val h = ShelfnarthexHost()
        h.dispatch(NarthexEvent.SetDoors(3))
        h.dispatch(NarthexEvent.SetPorch(800))
        assertTrue(h.state.congested)
        assertEquals(1, h.stats.congestedCount)
        assertEquals(ShelfnarthexMark.CONGESTED, h.lastMark)
        assertEquals(ShelfnarthexStage.Degraded, h.stage)
    }

    @Test
    fun `porch nine hundred stays not congested`() {
        val h = ShelfnarthexHost()
        h.dispatch(NarthexEvent.SetDoors(3))
        h.dispatch(NarthexEvent.SetPorch(900))
        assertFalse(h.state.congested)
        assertEquals(0, h.stats.congestedCount)
    }

    @Test
    fun `doors below one and above six both clamp`() {
        val h = ShelfnarthexHost()
        h.dispatch(NarthexEvent.SetDoors(0))
        assertEquals(1, h.state.spec.doors)
        h.dispatch(NarthexEvent.SetDoors(12))
        assertEquals(6, h.state.spec.doors)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfnarthexStage.Degraded, h.stage)
    }

    @Test
    fun `porch below six hundred and above three thousand both clamp`() {
        val h = ShelfnarthexHost()
        h.dispatch(NarthexEvent.SetDoors(3))
        h.dispatch(NarthexEvent.SetPorch(300))
        assertEquals(600, h.state.spec.porchMm)
        h.dispatch(NarthexEvent.SetPorch(4000))
        assertEquals(3000, h.state.spec.porchMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `porch before doors is rejected and stays empty`() {
        val h = ShelfnarthexHost()
        h.dispatch(NarthexEvent.SetPorch(1800))
        assertEquals(ShelfnarthexStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfnarthexMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same doors is idempotent and state unchanged`() {
        val h = ShelfnarthexHost()
        h.dispatch(NarthexEvent.SetDoors(3))
        h.dispatch(NarthexEvent.SetPorch(1800))
        val before = h.state.throughput
        h.dispatch(NarthexEvent.SetDoors(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfnarthexMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.throughput, 1e-6f)
        assertEquals(3, h.state.spec.doors)
    }

    @Test
    fun `repeated same porch is idempotent`() {
        val h = ShelfnarthexHost()
        h.dispatch(NarthexEvent.SetDoors(3))
        h.dispatch(NarthexEvent.SetPorch(1800))
        h.dispatch(NarthexEvent.SetPorch(1800))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1800, h.state.spec.porchMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfnarthexHost()
        h.dispatch(NarthexEvent.SetDoors(0))
        h.dispatch(NarthexEvent.SetPorch(4000))
        h.dispatch(NarthexEvent.Reset)
        assertEquals(ShelfnarthexStage.Empty, h.stage)
        assertEquals(0, h.state.spec.doors)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfnarthexHost()
        h.dispatch(NarthexEvent.SetDoors(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfnarthexStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：门数等于下限 1 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `doors equal lower bound clamps neither`() {
        val h = ShelfnarthexHost()
        h.dispatch(NarthexEvent.SetDoors(1))
        assertEquals(1, h.state.spec.doors)
        assertEquals(ShelfnarthexMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：廊宽等于上限 3000mm 不钳制，不计 clamped。
    @Test
    fun `porch equal upper bound clamps neither`() {
        val h = ShelfnarthexHost()
        h.dispatch(NarthexEvent.SetDoors(3))
        h.dispatch(NarthexEvent.SetPorch(3000))
        assertEquals(3000, h.state.spec.porchMm)
        assertEquals(0, h.stats.clampedCount)
    }
}
