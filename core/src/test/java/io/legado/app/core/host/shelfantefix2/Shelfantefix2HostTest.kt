package io.legado.app.core.host.shelfantefix2

import io.legado.app.core.host.shelfantefix2.Shelfantefix2Event
import io.legado.app.core.host.shelfantefix2.Shelfantefix2Host
import io.legado.app.core.host.shelfantefix2.Shelfantefix2Mark
import io.legado.app.core.host.shelfantefix2.Shelfantefix2Stage
import io.legado.app.core.host.shelfantefix2.Shelfantefix2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 瓦当状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Shelfantefix2HostTest {

    @Test
    fun `fresh host starts empty with zero seal and not leaking`() {
        val h = Shelfantefix2Host()
        assertEquals(Shelfantefix2Stage.Empty, h.stage)
        assertEquals(0f, h.state.seal, 1e-6f)
        assertFalse(h.state.leaking)
    }

    @Test
    fun `full tile clamped true computes full seal`() {
        val h = Shelfantefix2Host()
        h.dispatch(Shelfantefix2Event.SetFixed(true))
        h.dispatch(Shelfantefix2Event.SetTile(320))
        assertEquals(1f, h.state.seal, 1e-6f)
        assertFalse(h.state.leaking)
        assertEquals(Shelfantefix2Stage.Ready, h.stage)
    }

    @Test
    fun `half tile clamped true computes half seal`() {
        val h = Shelfantefix2Host()
        h.dispatch(Shelfantefix2Event.SetFixed(true))
        h.dispatch(Shelfantefix2Event.SetTile(160))
        assertEquals(0.5f, h.state.seal, 1e-6f)
        assertFalse(h.state.leaking)
    }

    @Test
    fun `unclamped wide tile seals zero and leaks`() {
        val h = Shelfantefix2Host()
        h.dispatch(Shelfantefix2Event.SetTile(320))
        h.dispatch(Shelfantefix2Event.SetFixed(false))
        assertEquals(0f, h.state.seal, 1e-6f)
        assertTrue(h.state.leaking)
        assertEquals(Shelfantefix2Mark.LEAKING, h.lastMark)
    }

    @Test
    fun `narrow tile clamped true still leaks`() {
        val h = Shelfantefix2Host()
        h.dispatch(Shelfantefix2Event.SetFixed(true))
        h.dispatch(Shelfantefix2Event.SetTile(80))
        assertEquals(0.25f, h.state.seal, 1e-6f)
        assertTrue(h.state.leaking)
        assertEquals(1, h.stats.leakingCount)
    }

    @Test
    fun `tile below floor and above ceiling both clamp`() {
        val h = Shelfantefix2Host()
        h.dispatch(Shelfantefix2Event.SetFixed(true))
        h.dispatch(Shelfantefix2Event.SetTile(30))
        assertEquals(60, h.state.spec.tileMm)
        h.dispatch(Shelfantefix2Event.SetTile(400))
        assertEquals(320, h.state.spec.tileMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfantefix2Stage.Degraded, h.stage)
    }

    @Test
    fun `fixed before tile is accepted without rejection`() {
        val h = Shelfantefix2Host()
        h.dispatch(Shelfantefix2Event.SetFixed(true))
        assertEquals(Shelfantefix2Stage.Empty, h.stage)
        assertEquals(0, h.stats.rejectedCount)
        h.dispatch(Shelfantefix2Event.SetTile(320))
        assertEquals(Shelfantefix2Stage.Ready, h.stage)
        assertTrue(h.state.spec.fixed)
    }

    @Test
    fun `repeated same tile is idempotent and state unchanged`() {
        val h = Shelfantefix2Host()
        h.dispatch(Shelfantefix2Event.SetFixed(true))
        h.dispatch(Shelfantefix2Event.SetTile(160))
        val before = h.state.seal
        h.dispatch(Shelfantefix2Event.SetTile(160))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfantefix2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.seal, 1e-6f)
        assertEquals(160, h.state.spec.tileMm)
    }

    @Test
    fun `repeated same fixed is idempotent`() {
        val h = Shelfantefix2Host()
        h.dispatch(Shelfantefix2Event.SetFixed(true))
        h.dispatch(Shelfantefix2Event.SetTile(320))
        h.dispatch(Shelfantefix2Event.SetFixed(true))
        assertEquals(1, h.stats.idempotentCount)
        assertTrue(h.state.spec.fixed)
    }

    @Test
    fun `tile at hundred stays sealed below threshold`() {
        val h = Shelfantefix2Host()
        h.dispatch(Shelfantefix2Event.SetFixed(true))
        h.dispatch(Shelfantefix2Event.SetTile(100))
        assertFalse(h.state.leaking)
        h.dispatch(Shelfantefix2Event.SetTile(99))
        assertTrue(h.state.leaking)
    }

    @Test
    fun `toggle fixed off drops seal and marks leak`() {
        val h = Shelfantefix2Host()
        h.dispatch(Shelfantefix2Event.SetFixed(true))
        h.dispatch(Shelfantefix2Event.SetTile(320))
        h.dispatch(Shelfantefix2Event.SetFixed(false))
        assertEquals(0f, h.state.seal, 1e-6f)
        assertTrue(h.state.leaking)
        assertEquals(Shelfantefix2Mark.LEAKING, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Shelfantefix2Host()
        h.dispatch(Shelfantefix2Event.SetTile(30))
        h.dispatch(Shelfantefix2Event.SetFixed(true))
        h.dispatch(Shelfantefix2Event.Reset)
        assertEquals(Shelfantefix2Stage.Empty, h.stage)
        assertEquals(60, h.state.spec.tileMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Shelfantefix2Host()
        h.dispatch(Shelfantefix2Event.SetTile(30))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Shelfantefix2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `remaining leaking on fixed event does not increment count again`() {
        val h = Shelfantefix2Host()
        h.dispatch(Shelfantefix2Event.SetTile(320))
        h.dispatch(Shelfantefix2Event.SetFixed(false))
        assertEquals(1, h.stats.leakingCount)
        h.dispatch(Shelfantefix2Event.SetFixed(false))
        assertEquals(1, h.stats.leakingCount)
        assertTrue(h.state.leaking)
    }
}
