package io.legado.app.core.host.inkminium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 铅丹墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkminiumHostTest {

    @Test
    fun `fresh host starts empty with zero redness and no darkening`() {
        val h = InkminiumHost()
        assertEquals(InkminiumStage.Empty, h.stage)
        assertEquals(0f, h.state.redness, 1e-4f)
        assertFalse(h.state.darkening)
    }

    @Test
    fun `set lead seeds condition and lands ready`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(35f))
        assertEquals(InkminiumStage.Ready, h.stage)
        assertEquals(35f, h.state.spec.leadOxideG, 1e-4f)
    }

    @Test
    fun `standard lead and mix compute half redness without darkening`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(35f))
        h.dispatch(InkminiumEvent.SetMix(4))
        // 35/70×0.6 + 4/8×0.4 = 0.3 + 0.2 = 0.5，不判发暗。
        assertEquals(0.5f, h.state.redness, 1e-4f)
        assertFalse(h.state.darkening)
        assertEquals(InkminiumStage.Ready, h.stage)
    }

    @Test
    fun `lead below zero clamps to zero and above seventy clamps to seventy`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(-5f))
        assertEquals(0f, h.state.spec.leadOxideG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkminiumEvent.SetLead(90f))
        assertEquals(70f, h.state.spec.leadOxideG, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `mix below zero clamps to zero and above eight clamps to eight`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(35f))
        h.dispatch(InkminiumEvent.SetMix(-3))
        assertEquals(0, h.state.spec.vinegarMixTimes)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkminiumEvent.SetMix(12))
        assertEquals(8, h.state.spec.vinegarMixTimes)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `excess lead with too few mixes marks darkening and degrades`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(60f))
        h.dispatch(InkminiumEvent.SetMix(1))
        assertTrue(h.state.darkening)
        assertEquals(1, h.stats.darkeningCount)
        assertEquals(InkminiumMark.DARKENED, h.lastMark)
        assertEquals(InkminiumStage.Degraded, h.stage)
    }

    @Test
    fun `lead exactly fifty five does not darken`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(55f))
        h.dispatch(InkminiumEvent.SetMix(1))
        assertFalse(h.state.darkening)
        assertEquals(InkminiumMark.PLAIN, h.lastMark)
    }

    @Test
    fun `mix exactly two does not darken`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(60f))
        h.dispatch(InkminiumEvent.SetMix(2))
        assertFalse(h.state.darkening)
        assertEquals(InkminiumMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max lead and mix yield full redness`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(70f))
        h.dispatch(InkminiumEvent.SetMix(8))
        assertEquals(1f, h.state.redness, 1e-4f)
        assertFalse(h.state.darkening)
    }

    @Test
    fun `repeating same lead and mix is idempotent`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(35f))
        h.dispatch(InkminiumEvent.SetMix(4))
        h.dispatch(InkminiumEvent.SetLead(35f))
        h.dispatch(InkminiumEvent.SetMix(4))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkminiumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.redness, 1e-4f)
    }

    @Test
    fun `set mix before lead is rejected and stays empty`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetMix(4))
        assertEquals(InkminiumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkminiumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite lead enters failed and later events are rejected`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(Float.NaN))
        assertEquals(InkminiumStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkminiumEvent.SetMix(4))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkminiumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(35f))
        h.dispatch(InkminiumEvent.SetMix(4))
        h.dispatch(InkminiumEvent.Reset)
        assertEquals(InkminiumStage.Empty, h.stage)
        assertEquals(0f, h.state.redness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(-5f))
        h.dispatch(InkminiumEvent.SetLead(40f))
        assertEquals(InkminiumStage.Degraded, h.stage)
        assertTrue(h.state.spec.leadOxideG == 40f)
    }

    @Test
    fun `darkening needs both conditions at once`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(55f))
        h.dispatch(InkminiumEvent.SetMix(1))
        assertFalse(h.state.darkening)
        val other = InkminiumHost()
        other.dispatch(InkminiumEvent.SetLead(60f))
        other.dispatch(InkminiumEvent.SetMix(2))
        assertFalse(other.state.darkening)
    }

    @Test
    fun `clamped lead with sufficient mix does not darken`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(90f))
        h.dispatch(InkminiumEvent.SetMix(4))
        assertTrue(h.state.spec.leadOxideG == 70f)
        assertFalse(h.state.darkening)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(-5f))
        h.dispatch(InkminiumEvent.SetLead(-5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkminiumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names lead field`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(Float.NaN))
        assertTrue(h.reason!!.contains("铅丹"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkminiumHost()
        h.dispatch(InkminiumEvent.SetLead(Float.POSITIVE_INFINITY))
        h.dispatch(InkminiumEvent.Reset)
        assertEquals(InkminiumStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkminiumMark.PLAIN, h.lastMark)
    }
}
