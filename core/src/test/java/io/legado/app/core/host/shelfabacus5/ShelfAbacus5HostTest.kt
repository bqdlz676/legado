package io.legado.app.core.host.shelfabacus5

import io.legado.app.core.host.shelfabacus5.Shelfabacus5Event
import io.legado.app.core.host.shelfabacus5.ShelfAbacus5Host
import io.legado.app.core.host.shelfabacus5.Shelfabacus5Mark
import io.legado.app.core.host.shelfabacus5.Shelfabacus5Stage
import io.legado.app.core.host.shelfabacus5.Shelfabacus5Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 柱顶平板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfAbacus5HostTest {

    @Test
    fun `fresh host starts empty with zero plate and not chipped`() {
        val h = ShelfAbacus5Host()
        assertEquals(Shelfabacus5Stage.Empty, h.stage)
        assertEquals(0f, h.state.plate, 1e-6f)
        assertFalse(h.state.chipped)
    }

    @Test
    fun `nine tiles and thirty six bevel computes full plate`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(9))
        h.dispatch(Shelfabacus5Event.SetBevel(36))
        assertEquals(1f, h.state.plate, 1e-6f)
        assertEquals(Shelfabacus5Stage.Ready, h.stage)
    }

    @Test
    fun `one tile and four bevel computes low plate`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(1))
        h.dispatch(Shelfabacus5Event.SetBevel(4))
        assertEquals(0.1111f, h.state.plate, 1e-3f)
    }

    @Test
    fun `five tiles and twenty bevel computes mid plate`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(5))
        h.dispatch(Shelfabacus5Event.SetBevel(20))
        assertEquals(0.5556f, h.state.plate, 1e-3f)
    }

    @Test
    fun `bevel eight marks chipped and counts`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(5))
        h.dispatch(Shelfabacus5Event.SetBevel(8))
        assertTrue(h.state.chipped)
        assertEquals(1, h.stats.chippedCount)
        assertEquals(Shelfabacus5Mark.CHIPPED, h.lastMark)
        assertEquals(Shelfabacus5Stage.Degraded, h.stage)
    }

    @Test
    fun `bevel ten stays not chipped`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(5))
        h.dispatch(Shelfabacus5Event.SetBevel(10))
        assertFalse(h.state.chipped)
        assertEquals(0, h.stats.chippedCount)
    }

    @Test
    fun `tiles below one clamp to one`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(-2))
        assertEquals(1, h.state.spec.tiles)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Shelfabacus5Mark.CLAMPED, h.lastMark)
        assertEquals(Shelfabacus5Stage.Degraded, h.stage)
    }

    @Test
    fun `tiles above nine clamp to nine`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(12))
        assertEquals(9, h.state.spec.tiles)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `bevel below four clamp to four`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(5))
        h.dispatch(Shelfabacus5Event.SetBevel(-3))
        assertEquals(4, h.state.spec.bevelMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `bevel above thirty six clamp to thirty six`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(5))
        h.dispatch(Shelfabacus5Event.SetBevel(40))
        assertEquals(36, h.state.spec.bevelMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `setting bevel before tiles stays empty and rejected`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetBevel(20))
        assertEquals(Shelfabacus5Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfabacus5Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical tiles is idempotent`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(5))
        h.dispatch(Shelfabacus5Event.SetBevel(20))
        h.dispatch(Shelfabacus5Event.SetTiles(5))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfabacus5Mark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical bevel is idempotent`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(5))
        h.dispatch(Shelfabacus5Event.SetBevel(20))
        h.dispatch(Shelfabacus5Event.SetBevel(20))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfabacus5Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `tiles set alone does not misjudge chipped`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(5))
        assertFalse(h.state.chipped)
        assertEquals(0f, h.state.plate, 1e-6f)
        assertEquals(Shelfabacus5Stage.Ready, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(12))
        h.dispatch(Shelfabacus5Event.SetBevel(40))
        h.dispatch(Shelfabacus5Event.Reset)
        assertEquals(Shelfabacus5Stage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(12))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Shelfabacus5Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `reset retains rejected chipped idempotent counters`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetBevel(20))
        h.dispatch(Shelfabacus5Event.SetTiles(5))
        h.dispatch(Shelfabacus5Event.SetBevel(8))
        h.dispatch(Shelfabacus5Event.SetBevel(8))
        h.dispatch(Shelfabacus5Event.Reset)
        assertEquals(Shelfabacus5Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.chippedCount)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `mixed batch tallies event success clamped`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(-2))
        h.dispatch(Shelfabacus5Event.SetBevel(-3))
        h.dispatch(Shelfabacus5Event.SetTiles(5))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        // 依 DP2 口径：success=被接受并改了状态的派发事件，含 clamped；两条钳制 + 一条普通共 3 次。
        assertEquals(3, snap["successCount"])
        assertEquals(2, snap["clampedCount"])
    }

    @Test
    fun `bevel before tiles does not count as success`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetBevel(20))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `repeat rejected bevel before tiles keeps empty stage`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetBevel(20))
        h.dispatch(Shelfabacus5Event.SetBevel(30))
        assertEquals(Shelfabacus5Stage.Empty, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `remaining chipped on tiles event does not increment count again`() {
        val h = ShelfAbacus5Host()
        h.dispatch(Shelfabacus5Event.SetTiles(5))
        h.dispatch(Shelfabacus5Event.SetBevel(8))
        assertEquals(1, h.stats.chippedCount)
        h.dispatch(Shelfabacus5Event.SetTiles(7))
        assertEquals(1, h.stats.chippedCount)
        assertTrue(h.state.chipped)
    }
}
