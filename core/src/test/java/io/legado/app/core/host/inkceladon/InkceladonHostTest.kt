package io.legado.app.core.host.inkceladon

import io.legado.app.core.host.inkceladon.InkceladonEvent
import io.legado.app.core.host.inkceladon.InkceladonHost
import io.legado.app.core.host.inkceladon.InkceladonMark
import io.legado.app.core.host.inkceladon.InkceladonStage
import io.legado.app.core.host.inkceladon.InkceladonStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 青瓷墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkceladonHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = InkceladonHost()
        assertEquals(InkceladonStage.Empty, h.stage)
        assertEquals(0f, h.state.jadeGlow, 1e-4f)
        assertFalse(h.state.crazed)
    }

    @Test
    fun `set glaze and temp yields ready moderate glow`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetGlaze(60f))
        h.dispatch(InkceladonEvent.SetTemp(1250f))
        assertEquals(InkceladonStage.Ready, h.stage)
        assertEquals(0.75f, h.state.jadeGlow, 1e-4f)
        assertFalse(h.state.crazed)
    }

    @Test
    fun `glow caps at one with full glaze and ideal temp`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetGlaze(120f))
        h.dispatch(InkceladonEvent.SetTemp(1250f))
        assertEquals(1.0f, h.state.jadeGlow, 1e-4f)
    }

    @Test
    fun `glaze below min and above max are clamped and degraded`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetGlaze(-1f))
        assertEquals(0f, h.state.spec.glazeG, 1e-4f)
        h.dispatch(InkceladonEvent.SetGlaze(121f))
        assertEquals(120f, h.state.spec.glazeG, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkceladonStage.Degraded, h.stage)
    }

    @Test
    fun `temp below min and above max are clamped and degraded`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetGlaze(60f))
        h.dispatch(InkceladonEvent.SetTemp(900f))
        assertEquals(1000f, h.state.spec.kilnTempC, 1e-4f)
        h.dispatch(InkceladonEvent.SetTemp(1500f))
        assertEquals(1400f, h.state.spec.kilnTempC, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkceladonStage.Degraded, h.stage)
    }

    @Test
    fun `high temp marks crazed and degrades`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetGlaze(60f))
        h.dispatch(InkceladonEvent.SetTemp(1350f))
        assertTrue(h.state.crazed)
        assertEquals(1, h.stats.crazedCount)
        assertEquals(InkceladonMark.CRAZED, h.lastMark)
        assertEquals(InkceladonStage.Degraded, h.stage)
    }

    @Test
    fun `crazed boundary excludes exactly thirteen thirty temp`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetGlaze(60f))
        h.dispatch(InkceladonEvent.SetTemp(1330f))
        assertFalse(h.state.crazed)
    }

    @Test
    fun `just above crazed boundary marks crazed`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetGlaze(60f))
        h.dispatch(InkceladonEvent.SetTemp(1331f))
        assertTrue(h.state.crazed)
    }

    @Test
    fun `repeated identical glaze is idempotent`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetGlaze(60f))
        h.dispatch(InkceladonEvent.SetTemp(1250f))
        h.dispatch(InkceladonEvent.SetGlaze(60f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkceladonMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical temp is idempotent`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetGlaze(60f))
        h.dispatch(InkceladonEvent.SetTemp(1250f))
        h.dispatch(InkceladonEvent.SetTemp(1250f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkceladonMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting temp before glaze stays empty and rejected`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetTemp(1250f))
        assertEquals(InkceladonStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkceladonMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetGlaze(60f))
        h.dispatch(InkceladonEvent.SetTemp(1250f))
        h.dispatch(InkceladonEvent.Reset)
        assertEquals(InkceladonStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite glaze enters failed and later events are rejected`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetGlaze(Float.POSITIVE_INFINITY))
        assertEquals(InkceladonStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkceladonEvent.SetGlaze(60f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkceladonMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite temp enters failed`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetGlaze(60f))
        h.dispatch(InkceladonEvent.SetTemp(Float.NaN))
        assertEquals(InkceladonStage.Failed, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetGlaze(121f))
        h.dispatch(InkceladonEvent.SetTemp(1250f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkceladonStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names glaze field`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetGlaze(Float.NaN))
        assertTrue(h.reason!!.contains("釉料量"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkceladonHost()
        h.dispatch(InkceladonEvent.SetGlaze(60f))
        h.dispatch(InkceladonEvent.SetTemp(Float.POSITIVE_INFINITY))
        h.dispatch(InkceladonEvent.Reset)
        assertEquals(InkceladonStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkceladonMark.PLAIN, h.lastMark)
    }
}
