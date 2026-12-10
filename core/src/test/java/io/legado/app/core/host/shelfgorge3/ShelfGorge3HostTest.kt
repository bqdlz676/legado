package io.legado.app.core.host.shelfgorge3

import io.legado.app.core.host.shelfgorge3.Shelfgorge3Event
import io.legado.app.core.host.shelfgorge3.ShelfGorge3Host
import io.legado.app.core.host.shelfgorge3.Shelfgorge3Mark
import io.legado.app.core.host.shelfgorge3.Shelfgorge3Stage
import io.legado.app.core.host.shelfgorge3.Shelfgorge3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 刻槽饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfGorge3HostTest {

    @Test
    fun `fresh host starts empty with zero carve and not blunt`() {
        val h = ShelfGorge3Host()
        assertEquals(Shelfgorge3Stage.Empty, h.stage)
        assertEquals(0f, h.state.carve, 1e-6f)
        assertFalse(h.state.blunt)
    }

    @Test
    fun `set flutes lands ready with configured flutes`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetFlutes(7))
        assertEquals(Shelfgorge3Stage.Ready, h.stage)
        assertEquals(7, h.state.spec.flutes)
    }

    @Test
    fun `full flutes and full sweep computes full carve`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetFlutes(12))
        h.dispatch(Shelfgorge3Event.SetSweep(80))
        assertEquals(1f, h.state.carve, 1e-6f)
        assertEquals(Shelfgorge3Stage.Ready, h.stage)
    }

    @Test
    fun `low flutes and low sweep computes baseline carve`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetFlutes(2))
        h.dispatch(Shelfgorge3Event.SetSweep(8))
        assertEquals(0.1333f, h.state.carve, 1e-3f)
    }

    @Test
    fun `mid values compute halfway carve`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetFlutes(7))
        h.dispatch(Shelfgorge3Event.SetSweep(44))
        assertEquals(0.5667f, h.state.carve, 1e-3f)
    }

    @Test
    fun `flutes below two and above twelve both clamp`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetFlutes(0))
        assertEquals(2, h.state.spec.flutes)
        h.dispatch(Shelfgorge3Event.SetFlutes(20))
        assertEquals(12, h.state.spec.flutes)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfgorge3Stage.Degraded, h.stage)
    }

    @Test
    fun `sweep below eight and above eighty both clamp`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetFlutes(7))
        h.dispatch(Shelfgorge3Event.SetSweep(3))
        assertEquals(8, h.state.spec.sweepMm)
        h.dispatch(Shelfgorge3Event.SetSweep(120))
        assertEquals(80, h.state.spec.sweepMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `sweep fifteen marks blunt and counts`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetFlutes(7))
        h.dispatch(Shelfgorge3Event.SetSweep(15))
        assertTrue(h.state.blunt)
        assertEquals(1, h.stats.bluntCount)
        assertEquals(Shelfgorge3Stage.Degraded, h.stage)
        assertEquals(Shelfgorge3Mark.BLUNT, h.lastMark)
    }

    @Test
    fun `sweep twenty stays not blunt`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetFlutes(7))
        h.dispatch(Shelfgorge3Event.SetSweep(20))
        assertFalse(h.state.blunt)
        assertEquals(0, h.stats.bluntCount)
    }

    @Test
    fun `repeated same flutes is idempotent and state unchanged`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetFlutes(7))
        val before = h.state.carve
        h.dispatch(Shelfgorge3Event.SetFlutes(7))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfgorge3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.carve, 1e-6f)
        assertEquals(7, h.state.spec.flutes)
    }

    @Test
    fun `repeated same sweep is idempotent`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetFlutes(7))
        h.dispatch(Shelfgorge3Event.SetSweep(44))
        h.dispatch(Shelfgorge3Event.SetSweep(44))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(44, h.state.spec.sweepMm)
    }

    @Test
    fun `sweep before flutes is rejected and stays empty`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetSweep(44))
        assertEquals(Shelfgorge3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
        assertEquals(Shelfgorge3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `second rejected event still counts rejection without success`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetSweep(15))
        h.dispatch(Shelfgorge3Event.SetSweep(20))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
        assertEquals(0, h.state.spec.sweepMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetFlutes(0))
        h.dispatch(Shelfgorge3Event.SetSweep(120))
        h.dispatch(Shelfgorge3Event.Reset)
        assertEquals(Shelfgorge3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.flutes)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetFlutes(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Shelfgorge3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `flutes only leaves carve zero and blunt false under guard`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetFlutes(12))
        assertEquals(Shelfgorge3Stage.Ready, h.stage)
        assertEquals(0f, h.state.carve, 1e-6f)
        assertFalse(h.state.blunt)
    }

    @Test
    fun `repeated flutes event does not re-count blunt`() {
        val h = ShelfGorge3Host()
        h.dispatch(Shelfgorge3Event.SetFlutes(7))
        h.dispatch(Shelfgorge3Event.SetSweep(15))
        assertTrue(h.state.blunt)
        assertEquals(1, h.stats.bluntCount)
        h.dispatch(Shelfgorge3Event.SetFlutes(8))
        assertTrue(h.state.blunt)
        assertEquals(1, h.stats.bluntCount)
    }
}
