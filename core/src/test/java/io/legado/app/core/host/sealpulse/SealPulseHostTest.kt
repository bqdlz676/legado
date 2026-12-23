package io.legado.app.core.host.sealpulse

import io.legado.app.core.host.sealpulse.SealMark
import io.legado.app.core.host.sealpulse.SealPhase
import io.legado.app.core.host.sealpulse.SealPulseEvent
import io.legado.app.core.host.sealpulse.SealPulseHost
import io.legado.app.core.host.sealpulse.SealPulseStats
import io.legado.app.core.host.sealpulse.SealSpec
import io.legado.app.core.host.sealpulse.SealStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 印章脉冲状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SealPulseHostTest {

    @Test
    fun `fresh host starts idle with zero pulse count`() {
        val h = SealPulseHost()
        assertEquals(SealStage.Empty, h.stage)
        assertEquals("IDLE", h.state.phase)
        assertEquals(0, h.state.pulseCount)
    }

    @Test
    fun `press moves to pressed and maps pressure to density`() {
        val h = SealPulseHost()
        h.dispatch(SealPulseEvent.Press(0.5f))
        assertEquals("PRESSED", h.state.phase)
        assertEquals(0.6f, h.state.spec.inkDensity, 1e-4f)
    }

    @Test
    fun `pressure above one saturates density at one and degrades`() {
        val h = SealPulseHost()
        h.dispatch(SealPulseEvent.Press(1.5f))
        assertEquals(1.0f, h.state.spec.inkDensity, 1e-4f)
        assertEquals(1, h.stats.saturatedCount)
        assertEquals(SealMark.SATURATED, h.lastMark)
        assertEquals(SealStage.Degraded, h.stage)
    }

    @Test
    fun `size dp out of range is clamped and stage degrades`() {
        val h = SealPulseHost()
        h.dispatch(SealPulseEvent.SetSpec(SealSpec(sizeDp = 10f, pressure = 0.4f, inkDensity = 0.5f)))
        assertEquals(24f, h.state.spec.sizeDp, 1e-4f)
        h.dispatch(SealPulseEvent.SetSpec(SealSpec(sizeDp = 200f, pressure = 0.4f, inkDensity = 0.5f)))
        assertEquals(96f, h.state.spec.sizeDp, 1e-4f)
        assertTrue(h.stats.clampedCount >= 2)
        assertEquals(SealStage.Degraded, h.stage)
    }

    @Test
    fun `second press while pressed is rejected`() {
        val h = SealPulseHost()
        h.dispatch(SealPulseEvent.Press(0.6f))
        h.dispatch(SealPulseEvent.Press(0.7f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(SealMark.REJECTED, h.lastMark)
    }

    @Test
    fun `release stamps once and returns to idle without waiting`() {
        val h = SealPulseHost()
        h.dispatch(SealPulseEvent.Press(0.8f))
        h.dispatch(SealPulseEvent.Release)
        assertEquals(1, h.state.pulseCount)
        assertEquals("IDLE", h.state.phase)
        assertEquals(1, h.stats.stampedCount)
        assertEquals(SealMark.STAMPED, h.lastMark)
    }

    @Test
    fun `release without press is rejected`() {
        val h = SealPulseHost()
        h.dispatch(SealPulseEvent.Release)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(SealMark.REJECTED, h.lastMark)
    }

    @Test
    fun `set spec clamps density into mapping band`() {
        val h = SealPulseHost()
        h.dispatch(SealPulseEvent.SetSpec(SealSpec(sizeDp = 48f, pressure = 0.4f, inkDensity = 1.7f)))
        assertEquals(1.0f, h.state.spec.inkDensity, 1e-4f)
        h.dispatch(SealPulseEvent.SetSpec(SealSpec(sizeDp = 48f, pressure = 0.4f, inkDensity = -0.2f)))
        assertEquals(0.2f, h.state.spec.inkDensity, 1e-4f)
    }

    @Test
    fun `phase whitelist resolves unknown and null back to idle`() {
        assertEquals(SealPhase.IDLE, SealPhase.fromName("WRONG"))
        assertEquals(SealPhase.IDLE, SealPhase.fromName(null))
        assertEquals(SealPhase.PRESSED, SealPhase.fromName("PRESSED"))
    }

    @Test
    fun `reset returns to empty idle sentinel`() {
        val h = SealPulseHost()
        h.dispatch(SealPulseEvent.Press(0.7f))
        h.dispatch(SealPulseEvent.Release)
        h.dispatch(SealPulseEvent.Reset)
        assertEquals(SealStage.Empty, h.stage)
        assertEquals(0, h.state.pulseCount)
        assertEquals("IDLE", h.state.phase)
    }

    @Test
    fun `non finite pressure enters failed with reason`() {
        val h = SealPulseHost()
        h.dispatch(SealPulseEvent.Press(Float.POSITIVE_INFINITY))
        assertEquals(SealStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = SealPulseHost()
        h.dispatch(SealPulseEvent.Press(0.9f))
        h.dispatch(SealPulseEvent.Release)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["stampedCount"])
        val emptySnap = SealPulseStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `zero pressure maps to lowest density`() {
        val h = SealPulseHost()
        h.dispatch(SealPulseEvent.Press(0f))
        assertEquals(0.2f, h.state.spec.inkDensity, 1e-4f)
    }
}
