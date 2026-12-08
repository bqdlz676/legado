package io.legado.app.core.host.inkwatchet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 淡靛蓝状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkwatchetHostTest {

    @Test
    fun `fresh host starts empty with zero paleness and no murky`() {
        val h = InkwatchetHost()
        assertEquals(InkwatchetStage.Empty, h.stage)
        assertEquals(0f, h.state.paleness, 1e-4f)
        assertFalse(h.state.murky)
    }

    @Test
    fun `set dilution seeds condition and lands ready`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(0.5f))
        assertEquals(InkwatchetStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.dilution, 1e-4f)
        assertFalse(h.state.murky)
    }

    @Test
    fun `standard dilution and grey compute half paleness without murky`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(0.5f))
        h.dispatch(InkwatchetEvent.SetGrey(0.5f))
        // 0.5×0.6 + 0.5×0.4 = 0.3 + 0.2 = 0.5，不浑浊。
        assertEquals(0.5f, h.state.paleness, 1e-4f)
        assertFalse(h.state.murky)
        assertEquals(InkwatchetStage.Ready, h.stage)
    }

    @Test
    fun `dilution below zero clamps to zero and counts clamped`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(-0.2f))
        assertEquals(0f, h.state.spec.dilution, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkwatchetMark.CLAMPED, h.lastMark)
        assertEquals(InkwatchetStage.Degraded, h.stage)
    }

    @Test
    fun `dilution above one clamps to one`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(1.5f))
        assertEquals(1f, h.state.spec.dilution, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `grey below zero clamps to zero and above one clamps to one`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(0.5f))
        h.dispatch(InkwatchetEvent.SetGrey(-0.1f))
        assertEquals(0f, h.state.spec.greyWhite, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkwatchetEvent.SetGrey(1.2f))
        assertEquals(1f, h.state.spec.greyWhite, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `high grey marks murky and degrades`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(0.5f))
        h.dispatch(InkwatchetEvent.SetGrey(0.95f))
        assertTrue(h.state.murky)
        assertEquals(1, h.stats.murkyCount)
        assertEquals(InkwatchetMark.MURKY, h.lastMark)
        assertEquals(InkwatchetStage.Degraded, h.stage)
    }

    @Test
    fun `grey exactly eighty five hundredths does not murky`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(0.5f))
        h.dispatch(InkwatchetEvent.SetGrey(0.85f))
        // 严格大于 0.85 才判浑浊，临界值 0.85 不判。
        assertFalse(h.state.murky)
        assertEquals(0.64f, h.state.paleness, 1e-4f)
    }

    @Test
    fun `dilution event reads back murky without double counting`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(0.5f))
        h.dispatch(InkwatchetEvent.SetGrey(0.95f))
        h.dispatch(InkwatchetEvent.SetDilution(0.8f))
        assertTrue(h.state.murky)
        assertEquals(1, h.stats.murkyCount)
        assertEquals(InkwatchetMark.PLAIN, h.lastMark)
    }

    @Test
    fun `paleness never exceeds one even at full dilution and grey`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(1f))
        h.dispatch(InkwatchetEvent.SetGrey(1f))
        assertEquals(1f, h.state.paleness, 1e-4f)
        assertTrue(h.state.paleness <= 1f)
    }

    @Test
    fun `repeating same dilution and grey is idempotent`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(0.5f))
        h.dispatch(InkwatchetEvent.SetGrey(0.5f))
        h.dispatch(InkwatchetEvent.SetDilution(0.5f))
        h.dispatch(InkwatchetEvent.SetGrey(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkwatchetMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.paleness, 1e-4f)
    }

    @Test
    fun `set grey before dilution is rejected and stays empty`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetGrey(0.5f))
        assertEquals(InkwatchetStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkwatchetMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan dilution enters failed and later events are rejected`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(Float.NaN))
        assertEquals(InkwatchetStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkwatchetEvent.SetGrey(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkwatchetMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite grey enters failed`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(0.5f))
        h.dispatch(InkwatchetEvent.SetGrey(Float.POSITIVE_INFINITY))
        assertEquals(InkwatchetStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(0.5f))
        h.dispatch(InkwatchetEvent.SetGrey(0.5f))
        h.dispatch(InkwatchetEvent.Reset)
        assertEquals(InkwatchetStage.Empty, h.stage)
        assertEquals(0f, h.state.paleness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(-0.2f))
        h.dispatch(InkwatchetEvent.SetDilution(0.5f))
        assertEquals(InkwatchetStage.Degraded, h.stage)
        assertEquals(0.5f, h.state.spec.dilution, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(-0.2f))
        h.dispatch(InkwatchetEvent.SetDilution(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkwatchetStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names dilution field`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(Float.NaN))
        assertTrue(h.reason!!.contains("稀释度"))
    }

    @Test
    fun `failed reason names grey field`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(0.5f))
        h.dispatch(InkwatchetEvent.SetGrey(Float.NaN))
        assertTrue(h.reason!!.contains("灰白调"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkwatchetHost()
        h.dispatch(InkwatchetEvent.SetDilution(Float.POSITIVE_INFINITY))
        h.dispatch(InkwatchetEvent.Reset)
        assertEquals(InkwatchetStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkwatchetMark.PLAIN, h.lastMark)
    }
}
