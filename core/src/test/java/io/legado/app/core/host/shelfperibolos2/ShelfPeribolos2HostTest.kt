package io.legado.app.core.host.shelfperibolos2

import io.legado.app.core.host.shelfperibolos2.ShelfPeribolos2Host
import io.legado.app.core.host.shelfperibolos2.ShelfPeribolos2Mark
import io.legado.app.core.host.shelfperibolos2.ShelfPeribolos2Stage
import io.legado.app.core.host.shelfperibolos2.ShelfPeribolos2Stats
import io.legado.app.core.host.shelfperibolos2.Shelfperibolos2Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 围院状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfPeribolos2HostTest {

    @Test
    fun `fresh host starts empty with zero enclosure and not open`() {
        val h = ShelfPeribolos2Host()
        assertEquals(ShelfPeribolos2Stage.Empty, h.stage)
        assertEquals(0f, h.state.enclosure, 1e-6f)
        assertFalse(h.state.open)
    }

    @Test
    fun `twelve walls and full court computes full enclosure`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(12))
        h.dispatch(Shelfperibolos2Event.SetCourt(5000))
        // enclosure=12/12×0.5+5000/5000×0.5=1.0；court 5000>4200 判 open，落 Degraded。
        assertEquals(1f, h.state.enclosure, 1e-6f)
        assertEquals(ShelfPeribolos2Stage.Degraded, h.stage)
    }

    @Test
    fun `two walls and minimal court computes low enclosure`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(2))
        h.dispatch(Shelfperibolos2Event.SetCourt(1000))
        assertEquals(0.1833f, h.state.enclosure, 1e-3f)
    }

    @Test
    fun `seven walls and middle court computes middle enclosure`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(7))
        h.dispatch(Shelfperibolos2Event.SetCourt(3000))
        assertEquals(0.5917f, h.state.enclosure, 1e-3f)
    }

    @Test
    fun `court beyond forty two hundred marks open and counts`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(7))
        h.dispatch(Shelfperibolos2Event.SetCourt(4400))
        assertTrue(h.state.open)
        assertEquals(1, h.stats.openCount)
        assertEquals(ShelfPeribolos2Mark.OPEN, h.lastMark)
        assertEquals(ShelfPeribolos2Stage.Degraded, h.stage)
    }

    @Test
    fun `court at forty two hundred stays not open`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(7))
        h.dispatch(Shelfperibolos2Event.SetCourt(4200))
        assertFalse(h.state.open)
        assertEquals(0, h.stats.openCount)
    }

    @Test
    fun `walls below two and above twelve both clamp`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(-1))
        assertEquals(2, h.state.spec.walls)
        h.dispatch(Shelfperibolos2Event.SetWalls(16))
        assertEquals(12, h.state.spec.walls)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfPeribolos2Stage.Degraded, h.stage)
    }

    @Test
    fun `court below thousand and above five thousand both clamp`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(7))
        h.dispatch(Shelfperibolos2Event.SetCourt(600))
        assertEquals(1000, h.state.spec.courtMm)
        h.dispatch(Shelfperibolos2Event.SetCourt(6200))
        assertEquals(5000, h.state.spec.courtMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `setting court before walls stays empty and rejected`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetCourt(3000))
        assertEquals(ShelfPeribolos2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfPeribolos2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `walls alone must not be judged open`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(12))
        assertFalse(h.state.open)
        assertEquals(0, h.stats.openCount)
    }

    @Test
    fun `repeated identical walls is idempotent`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(7))
        h.dispatch(Shelfperibolos2Event.SetCourt(3000))
        h.dispatch(Shelfperibolos2Event.SetWalls(7))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfPeribolos2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical court is idempotent`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(7))
        h.dispatch(Shelfperibolos2Event.SetCourt(3000))
        h.dispatch(Shelfperibolos2Event.SetCourt(3000))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfPeribolos2Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `clamped boundary repeated again is idempotent`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(16))
        assertEquals(12, h.state.spec.walls)
        h.dispatch(Shelfperibolos2Event.SetWalls(15))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `court flips open after moving beyond threshold`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(7))
        h.dispatch(Shelfperibolos2Event.SetCourt(4000))
        assertFalse(h.state.open)
        h.dispatch(Shelfperibolos2Event.SetCourt(4400))
        assertTrue(h.state.open)
        assertEquals(1, h.stats.openCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(16))
        h.dispatch(Shelfperibolos2Event.SetCourt(6200))
        h.dispatch(Shelfperibolos2Event.Reset)
        assertEquals(ShelfPeribolos2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.walls)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(16))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfPeribolos2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `accepted events increment success count`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(7))
        h.dispatch(Shelfperibolos2Event.SetCourt(3000))
        assertEquals(2, h.stats.successCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `idempotent event does not raise success count`() {
        val h = ShelfPeribolos2Host()
        h.dispatch(Shelfperibolos2Event.SetWalls(7))
        h.dispatch(Shelfperibolos2Event.SetWalls(7))
        assertEquals(1, h.stats.successCount)
        assertEquals(1, h.stats.idempotentCount)
    }
}
