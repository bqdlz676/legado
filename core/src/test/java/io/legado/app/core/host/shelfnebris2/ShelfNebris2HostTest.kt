package io.legado.app.core.host.shelfnebris2

import io.legado.app.core.host.shelfnebris2.ShelfNebris2Event
import io.legado.app.core.host.shelfnebris2.ShelfNebris2Host
import io.legado.app.core.host.shelfnebris2.ShelfNebris2Mark
import io.legado.app.core.host.shelfnebris2.ShelfNebris2Stage
import io.legado.app.core.host.shelfnebris2.ShelfNebris2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兽皮饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfNebris2HostTest {

    @Test
    fun `fresh host starts empty with zero drape and not ragged`() {
        val h = ShelfNebris2Host()
        assertEquals(ShelfNebris2Stage.Empty, h.stage)
        assertEquals(0f, h.state.drape, 1e-6f)
        assertFalse(h.state.ragged)
    }

    @Test
    fun `set patch lands ready with configured patch`() {
        val h = ShelfNebris2Host()
        h.dispatch(ShelfNebris2Event.SetPatch(7))
        assertEquals(ShelfNebris2Stage.Ready, h.stage)
        assertEquals(7, h.state.spec.patch)
    }

    @Test
    fun `full patch and full span computes full drape`() {
        val h = ShelfNebris2Host()
        h.dispatch(ShelfNebris2Event.SetPatch(15))
        h.dispatch(ShelfNebris2Event.SetSpan(900))
        assertEquals(1f, h.state.drape, 1e-6f)
        assertEquals(ShelfNebris2Stage.Ready, h.stage)
    }

    @Test
    fun `min patch and min span computes low drape`() {
        val h = ShelfNebris2Host()
        h.dispatch(ShelfNebris2Event.SetPatch(1))
        h.dispatch(ShelfNebris2Event.SetSpan(100))
        assertEquals(0.0844f, h.state.drape, 1e-3f)
    }

    @Test
    fun `mid values compute drape near half`() {
        val h = ShelfNebris2Host()
        h.dispatch(ShelfNebris2Event.SetPatch(7))
        h.dispatch(ShelfNebris2Event.SetSpan(450))
        assertEquals(0.48f, h.state.drape, 1e-6f)
    }

    @Test
    fun `patch below one and above fifteen both clamp`() {
        val h = ShelfNebris2Host()
        h.dispatch(ShelfNebris2Event.SetPatch(0))
        assertEquals(1, h.state.spec.patch)
        h.dispatch(ShelfNebris2Event.SetPatch(16))
        assertEquals(15, h.state.spec.patch)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfNebris2Stage.Degraded, h.stage)
    }

    @Test
    fun `span below hundred and above nine hundred both clamp`() {
        val h = ShelfNebris2Host()
        h.dispatch(ShelfNebris2Event.SetPatch(7))
        h.dispatch(ShelfNebris2Event.SetSpan(90))
        assertEquals(100, h.state.spec.spanMm)
        h.dispatch(ShelfNebris2Event.SetSpan(950))
        assertEquals(900, h.state.spec.spanMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `span below three hundred marks ragged and counts`() {
        val h = ShelfNebris2Host()
        h.dispatch(ShelfNebris2Event.SetPatch(7))
        h.dispatch(ShelfNebris2Event.SetSpan(250))
        assertTrue(h.state.ragged)
        assertEquals(1, h.stats.raggedCount)
        assertEquals(ShelfNebris2Stage.Degraded, h.stage)
        assertEquals(ShelfNebris2Mark.RAGGED, h.lastMark)
    }

    @Test
    fun `span at three hundred stays not ragged`() {
        val h = ShelfNebris2Host()
        h.dispatch(ShelfNebris2Event.SetPatch(7))
        h.dispatch(ShelfNebris2Event.SetSpan(300))
        assertFalse(h.state.ragged)
        assertEquals(0, h.stats.raggedCount)
    }

    @Test
    fun `repeated same patch is idempotent`() {
        val h = ShelfNebris2Host()
        h.dispatch(ShelfNebris2Event.SetPatch(7))
        h.dispatch(ShelfNebris2Event.SetSpan(450))
        h.dispatch(ShelfNebris2Event.SetPatch(7))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfNebris2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(7, h.state.spec.patch)
    }

    @Test
    fun `repeated same span is idempotent`() {
        val h = ShelfNebris2Host()
        h.dispatch(ShelfNebris2Event.SetPatch(7))
        h.dispatch(ShelfNebris2Event.SetSpan(450))
        h.dispatch(ShelfNebris2Event.SetSpan(450))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(450, h.state.spec.spanMm)
    }

    @Test
    fun `span before patch is rejected and stays empty`() {
        val h = ShelfNebris2Host()
        h.dispatch(ShelfNebris2Event.SetSpan(450))
        assertEquals(ShelfNebris2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfNebris2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfNebris2Host()
        h.dispatch(ShelfNebris2Event.SetPatch(0))
        h.dispatch(ShelfNebris2Event.SetSpan(950))
        h.dispatch(ShelfNebris2Event.Reset)
        assertEquals(ShelfNebris2Stage.Empty, h.stage)
        assertEquals(1, h.state.spec.patch)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfNebris2Host()
        h.dispatch(ShelfNebris2Event.SetPatch(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfNebris2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `repeated patch event does not re-count ragged`() {
        val h = ShelfNebris2Host()
        h.dispatch(ShelfNebris2Event.SetPatch(7))
        h.dispatch(ShelfNebris2Event.SetSpan(250))
        assertTrue(h.state.ragged)
        assertEquals(1, h.stats.raggedCount)
        h.dispatch(ShelfNebris2Event.SetPatch(8))
        assertTrue(h.state.ragged)
        assertEquals(1, h.stats.raggedCount)
    }
}
