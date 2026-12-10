package io.legado.app.core.host.waveform

import io.legado.app.core.host.waveform.WaveEvent
import io.legado.app.core.host.waveform.WaveMark
import io.legado.app.core.host.waveform.WaveMode
import io.legado.app.core.host.waveform.WaveStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 波形整形纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class WaveformHostTest {

    private fun host() = WaveformHost()

    @Test
    fun `initial state empty with zero eased`() {
        val h = host()
        assertEquals(0.0, h.state.eased, 1e-9)
        assertFalse(h.state.configured)
        assertEquals(WaveStage.Empty, h.stage)
    }

    @Test
    fun `select cubic lands ready`() {
        val h = host()
        h.dispatch(WaveEvent.Select(WaveMode.CUBIC))
        assertTrue(h.state.configured)
        assertEquals(WaveStage.Ready, h.stage)
    }

    @Test
    fun `cubic endpoint zero stays exact zero`() {
        val h = host()
        h.dispatch(WaveEvent.Select(WaveMode.CUBIC))
        h.dispatch(WaveEvent.Transform(raw = 0.0, nowMs = 0L))
        assertEquals(0.0, h.state.eased, 1e-9)
        assertEquals(WaveMark.ENDPOINT, h.lastMark)
        assertEquals(1, h.stats.endpointCount)
    }

    @Test
    fun `cubic endpoint one stays exact one`() {
        val h = host()
        h.dispatch(WaveEvent.Select(WaveMode.CUBIC))
        h.dispatch(WaveEvent.Transform(raw = 1.0, nowMs = 1L))
        assertEquals(1.0, h.state.eased, 1e-9)
        assertEquals(WaveMark.ENDPOINT, h.lastMark)
    }

    @Test
    fun `cubic half yields half eased`() {
        val h = host()
        h.dispatch(WaveEvent.Select(WaveMode.CUBIC))
        h.dispatch(WaveEvent.Transform(raw = 0.5, nowMs = 2L))
        assertEquals(0.5, h.state.eased, 1e-9)
        assertEquals(WaveMark.MID, h.lastMark)
    }

    @Test
    fun `cubic quarter yields cubic eased value`() {
        val h = host()
        h.dispatch(WaveEvent.Select(WaveMode.CUBIC))
        h.dispatch(WaveEvent.Transform(raw = 0.25, nowMs = 3L))
        assertEquals(0.15625, h.state.eased, 1e-9)
    }

    @Test
    fun `quintic endpoints stay exact zero and one`() {
        val h = host()
        h.dispatch(WaveEvent.Select(WaveMode.QUINTIC))
        h.dispatch(WaveEvent.Transform(raw = 0.0, nowMs = 4L))
        assertEquals(0.0, h.state.eased, 1e-9)
        h.dispatch(WaveEvent.Transform(raw = 1.0, nowMs = 5L))
        assertEquals(1.0, h.state.eased, 1e-9)
    }

    @Test
    fun `quintic half yields half eased`() {
        val h = host()
        h.dispatch(WaveEvent.Select(WaveMode.QUINTIC))
        h.dispatch(WaveEvent.Transform(raw = 0.5, nowMs = 6L))
        assertEquals(0.5, h.state.eased, 1e-9)
    }

    @Test
    fun `quintic quarter yields quintic eased value`() {
        val h = host()
        h.dispatch(WaveEvent.Select(WaveMode.QUINTIC))
        h.dispatch(WaveEvent.Transform(raw = 0.25, nowMs = 7L))
        assertEquals(0.103515625, h.state.eased, 1e-9)
    }

    @Test
    fun `negative raw clamps to zero and degrades`() {
        val h = host()
        h.dispatch(WaveEvent.Select(WaveMode.CUBIC))
        h.dispatch(WaveEvent.Transform(raw = -0.4, nowMs = 8L))
        assertEquals(0.0, h.state.raw, 1e-9)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(WaveMark.CLAMPED, h.lastMark)
        assertEquals(WaveStage.Degraded, h.stage)
    }

    @Test
    fun `raw above one clamps to one`() {
        val h = host()
        h.dispatch(WaveEvent.Select(WaveMode.CUBIC))
        h.dispatch(WaveEvent.Transform(raw = 1.6, nowMs = 9L))
        assertEquals(1.0, h.state.raw, 1e-9)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `non finite raw fails and counts invalid`() {
        val h = host()
        h.dispatch(WaveEvent.Select(WaveMode.CUBIC))
        h.dispatch(WaveEvent.Transform(raw = Double.NaN, nowMs = 10L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(WaveMark.INVALID, h.lastMark)
        assertEquals(WaveStage.Failed, h.stage)
    }

    @Test
    fun `transform before select stays off and empty`() {
        val h = host()
        h.dispatch(WaveEvent.Transform(raw = 0.5, nowMs = 11L))
        assertEquals(WaveMark.OFF, h.lastMark)
        assertEquals(WaveStage.Empty, h.stage)
        assertEquals(0, h.stats.transformCount)
    }

    @Test
    fun `reset clears mode and restores empty`() {
        val h = host()
        h.dispatch(WaveEvent.Select(WaveMode.CUBIC))
        h.dispatch(WaveEvent.Reset)
        assertFalse(h.state.configured)
        assertEquals(WaveStage.Empty, h.stage)
    }

    @Test
    fun `reset keeps accumulated clamped and event totals`() {
        val h = host()
        h.dispatch(WaveEvent.Select(WaveMode.CUBIC))
        h.dispatch(WaveEvent.Transform(raw = -0.4, nowMs = 12L))
        h.dispatch(WaveEvent.Reset)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `failed stage not overwritten by later legal transform`() {
        val h = host()
        h.dispatch(WaveEvent.Select(WaveMode.CUBIC))
        h.dispatch(WaveEvent.Transform(raw = Double.NaN, nowMs = 13L))
        h.dispatch(WaveEvent.Transform(raw = 0.5, nowMs = 14L))
        assertEquals(WaveStage.Failed, h.stage)
    }

    @Test
    fun `event total increments per dispatched event`() {
        val h = host()
        h.dispatch(WaveEvent.Select(WaveMode.CUBIC))
        h.dispatch(WaveEvent.Transform(raw = 0.5, nowMs = 15L))
        assertEquals(2, h.stats.eventTotal)
    }
}
