package io.legado.app.core.host.readingarmarium

import io.legado.app.core.host.readingarmarium.ArmariumSpec
import io.legado.app.core.host.readingarmarium.ReadingarmariumEvent
import io.legado.app.core.host.readingarmarium.ReadingarmariumHost
import io.legado.app.core.host.readingarmarium.ReadingarmariumMark
import io.legado.app.core.host.readingarmarium.ReadingarmariumStage
import io.legado.app.core.host.readingarmarium.ReadingarmariumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 藏书橱状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingarmariumHostTest {

    @Test
    fun `fresh host starts empty with zero retrievability and no damp`() {
        val h = ReadingarmariumHost()
        assertEquals(ReadingarmariumStage.Empty, h.stage)
        assertEquals(0f, h.state.retrievability, 1e-4f)
        assertFalse(h.state.damp)
        assertEquals(1, h.state.spec.shelfCount)
        assertEquals(10, h.state.spec.volumeCount)
    }

    @Test
    fun `set shelves seeds condition and lands ready`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetShelves(4))
        assertEquals(ReadingarmariumStage.Ready, h.stage)
        assertEquals(4, h.state.spec.shelfCount)
        assertEquals(0.21f, h.state.retrievability, 1e-4f)
        assertFalse(h.state.damp)
    }

    @Test
    fun `volume count blends into retrievability`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetShelves(4))
        h.dispatch(ReadingarmariumEvent.SetVolumes(300))
        assertEquals(0.5f, h.state.retrievability, 1e-4f)
    }

    @Test
    fun `shelf count out of range clamps to bounds`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetShelves(0))
        assertEquals(1, h.state.spec.shelfCount)
        h.dispatch(ReadingarmariumEvent.SetShelves(10))
        assertEquals(8, h.state.spec.shelfCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingarmariumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `volume count out of range clamps to bounds`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetShelves(4))
        h.dispatch(ReadingarmariumEvent.SetVolumes(5))
        assertEquals(10, h.state.spec.volumeCount)
        h.dispatch(ReadingarmariumEvent.SetVolumes(700))
        assertEquals(600, h.state.spec.volumeCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `seven shelves flag damp and count it`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetShelves(7))
        assertTrue(h.state.damp)
        assertEquals(1, h.stats.dampCount)
        assertEquals(ReadingarmariumMark.DAMP, h.lastMark)
        assertEquals(ReadingarmariumStage.Degraded, h.stage)
    }

    @Test
    fun `six shelves do not damp`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetShelves(6))
        assertFalse(h.state.damp)
        assertEquals(0, h.stats.dampCount)
    }

    @Test
    fun `set volumes before shelves is rejected and stays empty`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetVolumes(100))
        assertEquals(ReadingarmariumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingarmariumMark.REJECTED, h.lastMark)
        assertEquals(10, h.state.spec.volumeCount)
    }

    @Test
    fun `repeating same shelves and volumes is idempotent`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetShelves(4))
        h.dispatch(ReadingarmariumEvent.SetVolumes(300))
        h.dispatch(ReadingarmariumEvent.SetShelves(4))
        h.dispatch(ReadingarmariumEvent.SetVolumes(300))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingarmariumMark.IDEMPOTENT, h.lastMark)
        assertEquals(300, h.state.spec.volumeCount)
    }

    @Test
    fun `resubmitting a clamped shelf still counts clamped not idempotent`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetShelves(0))
        h.dispatch(ReadingarmariumEvent.SetShelves(0))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `max terms reach full retrievability`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetShelves(8))
        h.dispatch(ReadingarmariumEvent.SetVolumes(600))
        assertEquals(1f, h.state.retrievability, 1e-4f)
        assertTrue(h.state.damp)
    }

    @Test
    fun `min terms keep minimal retrievability`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetShelves(1))
        h.dispatch(ReadingarmariumEvent.SetVolumes(10))
        assertEquals(0.06f, h.state.retrievability, 1e-4f)
        assertFalse(h.state.damp)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetShelves(5))
        h.dispatch(ReadingarmariumEvent.SetVolumes(120))
        h.dispatch(ReadingarmariumEvent.Reset)
        assertEquals(ReadingarmariumStage.Empty, h.stage)
        assertFalse(h.state.damp)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded latch survives later normal input until reset`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetShelves(0))
        assertEquals(ReadingarmariumStage.Degraded, h.stage)
        h.dispatch(ReadingarmariumEvent.SetShelves(4))
        assertEquals(ReadingarmariumStage.Degraded, h.stage)
        h.dispatch(ReadingarmariumEvent.Reset)
        assertEquals(ReadingarmariumStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetShelves(0))
        h.dispatch(ReadingarmariumEvent.SetShelves(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ReadingarmariumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertEquals(ArmariumSpec(1, 10), h.state.spec)
    }

    @Test
    fun `damp clears when shelves reduced`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetShelves(7))
        h.dispatch(ReadingarmariumEvent.SetVolumes(300))
        assertTrue(h.state.damp)
        h.dispatch(ReadingarmariumEvent.SetShelves(6))
        assertFalse(h.state.damp)
        assertEquals(1, h.stats.dampCount)
        assertEquals(0.6f, h.state.retrievability, 1e-4f)
        assertEquals(ReadingarmariumStage.Degraded, h.stage)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingarmariumHost()
        h.dispatch(ReadingarmariumEvent.SetShelves(4))
        h.dispatch(ReadingarmariumEvent.SetVolumes(300))
        h.dispatch(ReadingarmariumEvent.SetVolumes(300))
        assertEquals(3, h.stats.eventTotal)
    }
}
