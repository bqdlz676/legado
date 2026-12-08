package io.legado.app.core.host.inkcadmiumorange2

import io.legado.app.core.host.inkcadmiumorange2.Inkcadmiumorange2Event
import io.legado.app.core.host.inkcadmiumorange2.InkCadmiumorange2Host
import io.legado.app.core.host.inkcadmiumorange2.Inkcadmiumorange2Mark
import io.legado.app.core.host.inkcadmiumorange2.Inkcadmiumorange2Stage
import io.legado.app.core.host.inkcadmiumorange2.InkCadmiumorange2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 镉橙状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkCadmiumorange2HostTest {

    @Test
    fun `fresh host starts empty with zero fiery and not muddy`() {
        val h = InkCadmiumorange2Host()
        assertEquals(Inkcadmiumorange2Stage.Empty, h.stage)
        assertEquals(0f, h.state.fiery, 1e-6f)
        assertFalse(h.state.muddy)
    }

    @Test
    fun `full charge and full cadmium computes full fiery`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(18))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(1f))
        assertEquals(1f, h.state.fiery, 1e-6f)
        // cadmiumRatio=1 > 0.87 muddy 闸门（判据④）→ Degraded（判据⑥）
        assertEquals(Inkcadmiumorange2Stage.Degraded, h.stage)
    }

    @Test
    fun `zero charge and zero cadmium computes zero fiery`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(0))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(0f))
        assertEquals(0f, h.state.fiery, 1e-6f)
    }

    @Test
    fun `half charge and half cadmium computes half fiery`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(9))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(0.5f))
        assertEquals(0.5f, h.state.fiery, 1e-6f)
    }

    @Test
    fun `cadmium ninety is muddy and eighty seven is not`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(9))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(0.9f))
        assertTrue(h.state.muddy)
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(0.87f))
        assertFalse(h.state.muddy)
    }

    @Test
    fun `charge below zero and above eighteen both clamp`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(-3))
        assertEquals(0, h.state.spec.charge)
        h.dispatch(Inkcadmiumorange2Event.SetCharge(24))
        assertEquals(18, h.state.spec.charge)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkcadmiumorange2Stage.Degraded, h.stage)
    }

    @Test
    fun `cadmium below zero and above one both clamp`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(9))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(-0.2f))
        assertEquals(0f, h.state.spec.cadmiumRatio, 1e-6f)
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(1.4f))
        assertEquals(1f, h.state.spec.cadmiumRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `setting cadmium before charge stays empty and rejected`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(0.5f))
        assertEquals(Inkcadmiumorange2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkcadmiumorange2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical charge is idempotent`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(9))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(0.5f))
        h.dispatch(Inkcadmiumorange2Event.SetCharge(9))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkcadmiumorange2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical cadmium is idempotent`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(9))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(0.5f))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkcadmiumorange2Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `high cadmium marks muddy and counts`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(9))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(0.9f))
        assertTrue(h.state.muddy)
        assertEquals(1, h.stats.muddyCount)
        assertEquals(Inkcadmiumorange2Mark.MUDDY, h.lastMark)
        assertEquals(Inkcadmiumorange2Stage.Degraded, h.stage)
    }

    @Test
    fun `cadmium eighty eight is muddy and eighty seven stays clear`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(9))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(0.88f))
        assertTrue(h.state.muddy)
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(0.87f))
        assertFalse(h.state.muddy)
        assertEquals(1, h.stats.muddyCount)
    }

    @Test
    fun `nan cadmium enters failed and counts invalid`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(9))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(Float.NaN))
        assertEquals(Inkcadmiumorange2Stage.Failed, h.stage)
        assertEquals(Inkcadmiumorange2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite cadmium enters failed and counts invalid`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(9))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(Float.POSITIVE_INFINITY))
        assertEquals(Inkcadmiumorange2Stage.Failed, h.stage)
        assertEquals(Inkcadmiumorange2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(9))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(Float.NaN))
        h.dispatch(Inkcadmiumorange2Event.SetCharge(12))
        assertEquals(Inkcadmiumorange2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkcadmiumorange2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(24))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(1.4f))
        h.dispatch(Inkcadmiumorange2Event.Reset)
        assertEquals(Inkcadmiumorange2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.charge)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(24))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkCadmiumorange2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `muddy flag does not fire before cadmium is set`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(9))
        assertFalse(h.state.muddy)
        assertEquals(0, h.stats.muddyCount)
    }

    @Test
    fun `failed reason names cadmium field`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(9))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(Float.NaN))
        assertTrue(h.reason!!.contains("镉比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(9))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(Float.POSITIVE_INFINITY))
        h.dispatch(Inkcadmiumorange2Event.Reset)
        assertEquals(Inkcadmiumorange2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkcadmiumorange2Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `second charge dispatch does not double count muddy`() {
        val h = InkCadmiumorange2Host()
        h.dispatch(Inkcadmiumorange2Event.SetCharge(9))
        h.dispatch(Inkcadmiumorange2Event.SetCadmium(0.9f))
        assertEquals(1, h.stats.muddyCount)
        h.dispatch(Inkcadmiumorange2Event.SetCharge(12))
        assertEquals(1, h.stats.muddyCount)
    }
}
