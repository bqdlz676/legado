package io.legado.app.core.host.shelfmutule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架托块状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfmutuleHostTest {

    @Test
    fun `fresh host starts empty with zero bearing and no hollow`() {
        val h = ShelfmutuleHost()
        assertEquals(ShelfmutuleStage.Empty, h.stage)
        assertEquals(0f, h.state.bearing, 1e-4f)
        assertFalse(h.state.hollow)
    }

    @Test
    fun `set blocks seeds condition and lands ready`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(10))
        assertEquals(ShelfmutuleStage.Ready, h.stage)
        assertEquals(10, h.state.spec.blockCount)
    }

    @Test
    fun `standard blocks and inset compute bearing without hollow`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(10))
        h.dispatch(ShelfmutuleEvent.SetInset(60f))
        // 10/20×0.5 + 60/120×0.5 = 0.25 + 0.25 = 0.5，不判脱空。
        assertEquals(0.5f, h.state.bearing, 1e-4f)
        assertFalse(h.state.hollow)
        assertEquals(ShelfmutuleStage.Ready, h.stage)
        assertEquals(ShelfmutuleMark.PLAIN, h.lastMark)
    }

    @Test
    fun `blocks below one clamps to one and counts clamped`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(0))
        assertEquals(1, h.state.spec.blockCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfmutuleMark.CLAMPED, h.lastMark)
        assertEquals(ShelfmutuleStage.Degraded, h.stage)
    }

    @Test
    fun `blocks above twenty clamps to twenty`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(25))
        assertEquals(20, h.state.spec.blockCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative inset clamps to ten and huge inset clamps to one twenty`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(10))
        h.dispatch(ShelfmutuleEvent.SetInset(-10f))
        assertEquals(10f, h.state.spec.insetMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ShelfmutuleEvent.SetInset(200f))
        assertEquals(120f, h.state.spec.insetMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `inset below thirty marks hollow and degrades`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(10))
        h.dispatch(ShelfmutuleEvent.SetInset(29f))
        assertTrue(h.state.hollow)
        assertEquals(1, h.stats.hollowCount)
        assertEquals(ShelfmutuleMark.HOLLOW, h.lastMark)
        assertEquals(ShelfmutuleStage.Degraded, h.stage)
    }

    @Test
    fun `inset exactly thirty does not hollow`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(10))
        h.dispatch(ShelfmutuleEvent.SetInset(30f))
        assertFalse(h.state.hollow)
        assertEquals(ShelfmutuleMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max blocks and inset yield full bearing`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(20))
        h.dispatch(ShelfmutuleEvent.SetInset(120f))
        assertEquals(1f, h.state.bearing, 1e-4f)
        assertFalse(h.state.hollow)
    }

    @Test
    fun `repeating same blocks and inset is idempotent`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(10))
        h.dispatch(ShelfmutuleEvent.SetInset(60f))
        h.dispatch(ShelfmutuleEvent.SetBlocks(10))
        h.dispatch(ShelfmutuleEvent.SetInset(60f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfmutuleMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.bearing, 1e-4f)
    }

    @Test
    fun `set inset before blocks is rejected and stays empty`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetInset(60f))
        assertEquals(ShelfmutuleStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfmutuleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite inset enters failed and later events are rejected`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(10))
        h.dispatch(ShelfmutuleEvent.SetInset(Float.NaN))
        assertEquals(ShelfmutuleStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfmutuleEvent.SetBlocks(8))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfmutuleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(10))
        h.dispatch(ShelfmutuleEvent.SetInset(60f))
        h.dispatch(ShelfmutuleEvent.Reset)
        assertEquals(ShelfmutuleStage.Empty, h.stage)
        assertEquals(0f, h.state.bearing, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(0))
        h.dispatch(ShelfmutuleEvent.SetBlocks(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfmutuleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `blocks alone do not report hollow until inset arrives`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(6))
        assertFalse(h.state.hollow)
        assertEquals(0, h.stats.hollowCount)
        h.dispatch(ShelfmutuleEvent.SetInset(29.9f))
        assertTrue(h.state.hollow)
    }

    // 主路径：托块数等于下限 1 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `blocks equal lower bound clamps neither`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(1))
        assertEquals(1, h.state.spec.blockCount)
        assertEquals(ShelfmutuleMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：嵌墙深等于上限 120mm 不钳制，不计 clamped。
    @Test
    fun `inset equal upper bound clamps neither`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(10))
        h.dispatch(ShelfmutuleEvent.SetInset(120f))
        assertEquals(120f, h.state.spec.insetMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `repeated blocks event does not re-count hollow`() {
        val h = ShelfmutuleHost()
        h.dispatch(ShelfmutuleEvent.SetBlocks(10))
        h.dispatch(ShelfmutuleEvent.SetInset(29f))
        assertTrue(h.state.hollow)
        assertEquals(1, h.stats.hollowCount)
        h.dispatch(ShelfmutuleEvent.SetBlocks(11))
        assertTrue(h.state.hollow)
        assertEquals(1, h.stats.hollowCount)
    }
}
