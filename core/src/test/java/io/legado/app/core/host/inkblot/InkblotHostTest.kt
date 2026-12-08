package io.legado.app.core.host.inkblot

import io.legado.app.core.host.inkblot.InkblotEvent
import io.legado.app.core.host.inkblot.InkblotHost
import io.legado.app.core.host.inkblot.InkblotMark
import io.legado.app.core.host.inkblot.InkblotStage
import io.legado.app.core.host.inkblot.InkblotStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨点状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkblotHostTest {

    @Test
    fun `fresh host starts empty with zero accent and no dirt`() {
        val h = InkblotHost()
        assertEquals(InkblotStage.Empty, h.stage)
        assertEquals(0f, h.state.accent, 1e-4f)
        assertFalse(h.state.dirty)
    }

    @Test
    fun `set radius seeds condition and leaves host non empty`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(2f))
        assertTrue(h.stage != InkblotStage.Empty)
        assertEquals(2f, h.state.spec.dotRadiusMm, 1e-4f)
    }

    @Test
    fun `centered radius and full concentration reach full accent without dirt`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(2f))
        h.dispatch(InkblotEvent.SetConcentration(1f))
        // (1 − 0/8)×0.5 + 1×0.5 = 0.5 + 0.5 = 1.0，不判脏点。
        assertEquals(1f, h.state.accent, 1e-4f)
        assertFalse(h.state.dirty)
        assertEquals(InkblotStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `large dense blot is flagged dirty`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(6f))
        h.dispatch(InkblotEvent.SetConcentration(0.9f))
        // (1 − |6−2|/8)×0.5 + 0.9×0.5 = 0.25 + 0.45 = 0.7；6 > 5 且 0.9 > 0.8 判脏。
        assertEquals(0.7f, h.state.accent, 1e-3f)
        assertTrue(h.state.dirty)
        assertEquals(1, h.stats.dirtyCount)
        assertEquals(InkblotMark.DIRTY, h.lastMark)
        assertEquals(InkblotStage.Degraded, h.stage)
    }

    @Test
    fun `radius exactly five does not dirty`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(5f))
        h.dispatch(InkblotEvent.SetConcentration(0.9f))
        // (1 − 3/8)×0.5 + 0.45 = 0.3125 + 0.45 = 0.7625；点径闸门严格大于，等号不成立。
        assertEquals(0.7625f, h.state.accent, 1e-3f)
        assertFalse(h.state.dirty)
    }

    @Test
    fun `concentration exactly eight does not dirty`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(6f))
        h.dispatch(InkblotEvent.SetConcentration(0.8f))
        // (1 − 4/8)×0.5 + 0.8×0.5 = 0.25 + 0.4 = 0.65；墨浓闸门严格大于，等号不成立。
        assertEquals(0.65f, h.state.accent, 1e-3f)
        assertFalse(h.state.dirty)
    }

    @Test
    fun `radius below point two clamps to point two and counts clamped`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(-1f))
        assertEquals(0.2f, h.state.spec.dotRadiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkblotMark.CLAMPED, h.lastMark)
        assertEquals(InkblotStage.Degraded, h.stage)
    }

    @Test
    fun `radius above eight clamps to eight`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(12f))
        assertEquals(8f, h.state.spec.dotRadiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `concentration below zero clamps to zero`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(2f))
        h.dispatch(InkblotEvent.SetConcentration(-0.5f))
        assertEquals(0f, h.state.spec.inkConcentration, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkblotMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `concentration above one clamps to one`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(2f))
        h.dispatch(InkblotEvent.SetConcentration(1.4f))
        assertEquals(1f, h.state.spec.inkConcentration, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same radius and concentration is idempotent`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(2f))
        h.dispatch(InkblotEvent.SetConcentration(0.5f))
        h.dispatch(InkblotEvent.SetRadius(2f))
        h.dispatch(InkblotEvent.SetConcentration(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkblotMark.IDEMPOTENT, h.lastMark)
        // (1 − 0/8)×0.5 + 0.5×0.5 = 0.5 + 0.25 = 0.75。
        assertEquals(0.75f, h.state.accent, 1e-3f)
    }

    @Test
    fun `concentration before radius is rejected and stays empty`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetConcentration(0.5f))
        assertEquals(InkblotStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkblotMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite radius enters failed and later events are rejected`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(2f))
        h.dispatch(InkblotEvent.SetRadius(Float.NaN))
        assertEquals(InkblotStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkblotEvent.SetRadius(8f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkblotMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite radius enters failed`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(Float.POSITIVE_INFINITY))
        assertEquals(InkblotStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(2f))
        h.dispatch(InkblotEvent.SetConcentration(1f))
        h.dispatch(InkblotEvent.Reset)
        assertEquals(InkblotStage.Empty, h.stage)
        assertEquals(0f, h.state.accent, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(-1f))
        h.dispatch(InkblotEvent.SetRadius(2f))
        assertEquals(InkblotStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(-1f))
        h.dispatch(InkblotEvent.SetConcentration(0.5f))
        h.dispatch(InkblotEvent.SetConcentration(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkblotStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names radius field`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(2f))
        h.dispatch(InkblotEvent.SetRadius(Float.NaN))
        assertTrue(h.reason!!.contains("点径"))
    }

    @Test
    fun `non finite concentration enters failed`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(2f))
        h.dispatch(InkblotEvent.SetConcentration(Float.NaN))
        assertEquals(InkblotStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkblotEvent.SetConcentration(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkblotMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite concentration enters failed`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(2f))
        h.dispatch(InkblotEvent.SetConcentration(Float.POSITIVE_INFINITY))
        assertEquals(InkblotStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkblotHost()
        h.dispatch(InkblotEvent.SetRadius(2f))
        h.dispatch(InkblotEvent.SetRadius(Float.POSITIVE_INFINITY))
        h.dispatch(InkblotEvent.Reset)
        assertEquals(InkblotStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkblotMark.PLAIN, h.lastMark)
    }
}
