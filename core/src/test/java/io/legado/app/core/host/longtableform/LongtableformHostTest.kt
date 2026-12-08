package io.legado.app.core.host.longtableform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 案面形制纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 覆盖正常、零值边界、负值、NaN、超上限、挠度超限、幂等与复位。
 */
class LongtableformHostTest {

    private fun host() = LongtableformHost()

    private fun inspect(h: LongtableformHost, length: Double, width: Double, thick: Double, nowMs: Long = 0L) {
        h.dispatch(FormEvent.Inspect(lengthMm = length, widthMm = width, thickMm = thick, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `normal case resolves ready with area`() {
        val h = host()
        inspect(h, 1200.0, 600.0, 30.0)
        assertTrue(h.state.resolved)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals(FormStage.Ready, h.stage)
        assertEquals(720000.0, h.state.areaMm2, 1e-6)
    }

    @Test
    fun `wood volume equals length times width times thick`() {
        val h = host()
        inspect(h, 1200.0, 600.0, 30.0)
        assertEquals(21600000.0, h.state.volumeMm3, 1e-3)
    }

    @Test
    fun `normal beam deflection positive and within limit`() {
        val h = host()
        inspect(h, 1200.0, 600.0, 30.0)
        assertTrue(h.state.deflectionMm > 0.0)
        assertTrue(h.state.withinLimit)
        assertTrue(h.state.deflectionMm <= h.state.allowableDeflectionMm)
    }

    @Test
    fun `length zero returns empty reason without throw`() {
        val h = host()
        inspect(h, 0.0, 600.0, 30.0)
        assertEquals(FormReason.LENGTH_ZERO, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0.0, h.state.areaMm2, 1e-6)
        assertEquals(0.0, h.state.deflectionMm, 1e-6)
    }

    @Test
    fun `width zero returns empty reason`() {
        val h = host()
        inspect(h, 1200.0, 0.0, 30.0)
        assertEquals(FormReason.WIDTH_ZERO, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `thick zero guards divide by zero`() {
        val h = host()
        inspect(h, 1200.0, 600.0, 0.0)
        assertEquals(FormReason.THICK_ZERO, h.state.reason)
        assertEquals(0.0, h.state.momentInertia, 1e-6)
        assertEquals(0.0, h.state.deflectionMm, 1e-6)
        assertEquals(0.0, h.state.spanThickRatio, 1e-6)
    }

    @Test
    fun `negative length falls failed with error code`() {
        val h = host()
        inspect(h, -1200.0, 600.0, 30.0)
        assertEquals(FormReason.NEGATIVE_INPUT, h.state.reason)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(LongtableformHost.CODE_NEGATIVE_INPUT, h.reasonCode)
        assertFalse(h.state.resolved)
    }

    @Test
    fun `oversize length returns over limit`() {
        val h = host()
        inspect(h, 6000.0, 600.0, 30.0)
        assertEquals(FormReason.OVER_LIMIT, h.state.reason)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(LongtableformHost.CODE_OVER_LIMIT, h.reasonCode)
    }

    @Test
    fun `oversize thick returns over limit`() {
        val h = host()
        inspect(h, 1200.0, 600.0, 250.0)
        assertEquals(FormReason.OVER_LIMIT, h.state.reason)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `nan length returns nan reason`() {
        val h = host()
        inspect(h, Double.NaN, 600.0, 30.0)
        assertEquals(FormReason.NAN_INPUT, h.state.reason)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(LongtableformHost.CODE_NAN_INPUT, h.reasonCode)
    }

    @Test
    fun `nan width also intercepted before zero check`() {
        val h = host()
        inspect(h, 1200.0, Double.NaN, 30.0)
        assertEquals(FormReason.NAN_INPUT, h.state.reason)
        assertTrue(h.stats.nanCount >= 1)
    }

    @Test
    fun `long thin beam degrades beyond deflection limit`() {
        val h = host()
        inspect(h, 5000.0, 600.0, 15.0)
        assertEquals(FormStage.Degraded, h.stage)
        assertFalse(h.state.withinLimit)
        assertFalse(h.state.resolved)
        assertTrue(h.state.deflectionMm > h.state.allowableDeflectionMm)
    }

    @Test
    fun `idempotent repeated inspect keeps stable state`() {
        val h = host()
        inspect(h, 1200.0, 600.0, 30.0)
        val first = h.state
        inspect(h, 1200.0, 600.0, 30.0)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(first.areaMm2, h.state.areaMm2, 1e-6)
        assertEquals(first.deflectionMm, h.state.deflectionMm, 1e-6)
    }

    @Test
    fun `reset clears state but retains cumulative stats`() {
        val h = host()
        inspect(h, 1200.0, 600.0, 30.0)
        h.dispatch(FormEvent.Reset)
        assertEquals(FormStage.Empty, h.stage)
        assertFalse(h.state.resolved)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `boundary unit dimensions one millimeter stay computable`() {
        val h = host()
        inspect(h, 1.0, 1.0, 1.0)
        // 1 mm 见方属边角料，挠度比超限落 Degraded；关键是不抛异常、面积可算。
        assertEquals(FormStage.Degraded, h.stage)
        assertEquals(1.0, h.state.areaMm2, 1e-6)
        assertTrue(h.state.deflectionMm > 0.0)
    }

    @Test
    fun `span thick ratio and deflection ratio recorded`() {
        val h = host()
        inspect(h, 1200.0, 600.0, 30.0)
        assertEquals(40.0, h.state.spanThickRatio, 1e-6)
        assertTrue(h.state.deflectionRatio >= 0.0)
    }

    @Test
    fun `oversize width returns over limit`() {
        val h = host()
        inspect(h, 1200.0, 2500.0, 30.0)
        assertEquals(FormReason.OVER_LIMIT, h.state.reason)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `allowable deflection equals span over 250`() {
        val h = host()
        inspect(h, 1200.0, 600.0, 30.0)
        assertEquals(4.8, h.state.allowableDeflectionMm, 1e-6)
    }

    @Test
    fun `cumulative counts for zero thick over limit and degraded`() {
        val h = host()
        inspect(h, 1200.0, 2500.0, 30.0)
        inspect(h, 1200.0, 600.0, 0.0)
        inspect(h, 5000.0, 600.0, 15.0)
        assertEquals(1, h.stats.overLimitCount)
        assertEquals(1, h.stats.zeroThickCount)
        assertEquals(1, h.stats.degradedCount)
    }
}
