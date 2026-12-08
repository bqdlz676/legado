package io.legado.app.core.host.wavetrace

import io.legado.app.core.host.wavetrace.TraceEvent
import io.legado.app.core.host.wavetrace.TraceMark
import io.legado.app.core.host.wavetrace.TraceStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻页轨迹采样纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class WavetraceHostTest {

    private fun host() = WavetraceHost()

    private fun define(h: WavetraceHost) {
        h.dispatch(TraceEvent.Define(startX = 0.0, startY = 0.0, endX = 100.0, endY = 0.0, bend = 20.0))
    }

    @Test
    fun `initial state empty with zero point`() {
        val h = host()
        assertEquals(0.0, h.state.x, 1e-9)
        assertEquals(0.0, h.state.y, 1e-9)
        assertFalse(h.state.configured)
        assertEquals(TraceStage.Empty, h.stage)
    }

    @Test
    fun `valid define lands ready and configured`() {
        val h = host()
        define(h)
        assertTrue(h.state.configured)
        assertEquals(TraceStage.Ready, h.stage)
    }

    @Test
    fun `sample at start yields origin with zero bow`() {
        val h = host()
        define(h)
        h.dispatch(TraceEvent.Sample(ratio = 0.0, nowMs = 0L))
        assertEquals(0.0, h.state.x, 1e-9)
        assertEquals(0.0, h.state.y, 1e-9)
        assertEquals(0.0, h.state.curvature, 1e-9)
        assertEquals(TraceMark.ENDPOINT, h.lastMark)
        assertEquals(1, h.stats.endpointCount)
    }

    @Test
    fun `sample at end yields endpoint with zero bow`() {
        val h = host()
        define(h)
        h.dispatch(TraceEvent.Sample(ratio = 1.0, nowMs = 1L))
        assertEquals(100.0, h.state.x, 1e-9)
        assertEquals(0.0, h.state.y, 1e-9)
        assertEquals(0.0, h.state.curvature, 1e-9)
        assertEquals(TraceMark.ENDPOINT, h.lastMark)
    }

    @Test
    fun `sample at midpoint yields halfway and full bow`() {
        val h = host()
        define(h)
        h.dispatch(TraceEvent.Sample(ratio = 0.5, nowMs = 2L))
        assertEquals(50.0, h.state.x, 1e-9)
        assertEquals(20.0, h.state.y, 1e-9)
        assertEquals(20.0, h.state.curvature, 1e-9)
        assertEquals(TraceMark.MID, h.lastMark)
    }

    @Test
    fun `sample at quarter yields quarter position and quarter bow`() {
        val h = host()
        define(h)
        h.dispatch(TraceEvent.Sample(ratio = 0.25, nowMs = 3L))
        // 横向位置走三次缓入缓出：eased=3t²−2t³=3×0.0625−2×0.015625=0.15625，x=100×0.15625=15.625（Host.kt:107,121,149）。
        assertEquals(15.625, h.state.x, 1e-9)
        assertEquals(15.0, h.state.y, 1e-9)
        assertEquals(15.0, h.state.curvature, 1e-9)
    }

    @Test
    fun `negative ratio clamps to start and degrades`() {
        val h = host()
        define(h)
        h.dispatch(TraceEvent.Sample(ratio = -0.25, nowMs = 4L))
        assertEquals(0.0, h.state.x, 1e-9)
        assertEquals(0.0, h.state.y, 1e-9)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(TraceMark.CLAMPED, h.lastMark)
        assertEquals(TraceStage.Degraded, h.stage)
    }

    @Test
    fun `ratio above one clamps to end and degrades`() {
        val h = host()
        define(h)
        h.dispatch(TraceEvent.Sample(ratio = 1.5, nowMs = 5L))
        assertEquals(100.0, h.state.x, 1e-9)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(TraceStage.Degraded, h.stage)
    }

    @Test
    fun `zero length chord falls back to vertical normal`() {
        val h = host()
        h.dispatch(TraceEvent.Define(startX = 0.0, startY = 0.0, endX = 0.0, endY = 0.0, bend = 10.0))
        h.dispatch(TraceEvent.Sample(ratio = 0.5, nowMs = 6L))
        assertEquals(0.0, h.state.x, 1e-9)
        assertEquals(10.0, h.state.y, 1e-9)
    }

    @Test
    fun `negative bend bows to opposite side`() {
        val h = host()
        h.dispatch(TraceEvent.Define(startX = 0.0, startY = 0.0, endX = 100.0, endY = 0.0, bend = -20.0))
        h.dispatch(TraceEvent.Sample(ratio = 0.5, nowMs = 7L))
        assertEquals(-20.0, h.state.y, 1e-9)
        assertEquals(-20.0, h.state.curvature, 1e-9)
    }

    @Test
    fun `non finite define fails and counts invalid`() {
        val h = host()
        h.dispatch(TraceEvent.Define(startX = Double.NaN, startY = 0.0, endX = 100.0, endY = 0.0, bend = 20.0))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(TraceMark.INVALID, h.lastMark)
        assertEquals(TraceStage.Failed, h.stage)
    }

    @Test
    fun `non finite sample ratio fails`() {
        val h = host()
        define(h)
        h.dispatch(TraceEvent.Sample(ratio = Double.POSITIVE_INFINITY, nowMs = 8L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(TraceStage.Failed, h.stage)
    }

    @Test
    fun `sample before define stays off and empty`() {
        val h = host()
        h.dispatch(TraceEvent.Sample(ratio = 0.5, nowMs = 9L))
        assertEquals(TraceMark.OFF, h.lastMark)
        assertEquals(TraceStage.Empty, h.stage)
        assertEquals(0, h.stats.sampleCount)
    }

    @Test
    fun `reset clears trace and restores empty`() {
        val h = host()
        define(h)
        h.dispatch(TraceEvent.Reset)
        assertFalse(h.state.configured)
        assertEquals(TraceStage.Empty, h.stage)
    }

    @Test
    fun `reset keeps accumulated sample and event totals`() {
        val h = host()
        define(h)
        h.dispatch(TraceEvent.Sample(ratio = 0.5, nowMs = 10L))
        h.dispatch(TraceEvent.Reset)
        assertEquals(1, h.stats.sampleCount)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `failed stage not overwritten by later legal sample`() {
        val h = host()
        define(h)
        h.dispatch(TraceEvent.Sample(ratio = Double.POSITIVE_INFINITY, nowMs = 11L))
        h.dispatch(TraceEvent.Sample(ratio = 0.5, nowMs = 12L))
        assertEquals(TraceStage.Failed, h.stage)
    }

    @Test
    fun `event total increments per dispatched event`() {
        val h = host()
        define(h)
        h.dispatch(TraceEvent.Sample(ratio = 0.5, nowMs = 13L))
        assertEquals(2, h.stats.eventTotal)
    }
}
