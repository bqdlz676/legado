package io.legado.app.core.host.canalform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 梯形渠断面纯 JVM 单测：逐条对照派单判据，断言具体值或容差——改坏公式或顺位即变红。
 */
class CanalformHostTest {

    private fun host() = CanalformHost()

    private fun inspect(
        h: CanalformHost,
        b: Double = 2.0,
        m: Double = 1.0,
        i: Double = 0.0004,
        depth: Double = 1.0,
        n: Double = 0.025,
    ) {
        h.dispatch(CanalFormEvent.Inspect(b, m, i, depth, n, 0L))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(CanalFormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0.0, h.stats.dischargeMax, 0.0)
    }

    @Test
    fun `normal section resolves ready`() {
        val h = host()
        inspect(h)
        assertTrue(h.state.resolved)
        assertEquals(CanalFormReason.READY, h.state.reason)
        assertEquals(CanalFormStage.Ready, h.stage)
    }

    @Test
    fun `area follows trapezoid formula`() {
        val h = host()
        inspect(h, b = 2.0, m = 1.0, depth = 1.0)
        assertEquals(3.0, h.state.area, 1e-9)
    }

    @Test
    fun `wet perimeter follows side slope formula`() {
        val h = host()
        inspect(h, b = 2.0, m = 1.0, depth = 1.0)
        val expect = 2.0 + 2.0 * 1.0 * Math.sqrt(2.0)
        assertEquals(expect, h.state.wetPerimeter, 1e-9)
    }

    @Test
    fun `hydraulic radius equals area over perimeter`() {
        val h = host()
        inspect(h)
        assertEquals(h.state.area / h.state.wetPerimeter, h.state.hydraulicRadius, 1e-9)
    }

    @Test
    fun `velocity and discharge are positive`() {
        val h = host()
        inspect(h)
        assertTrue(h.state.velocity > 0.0)
        assertTrue(h.state.discharge > 0.0)
        assertEquals(h.state.area * h.state.velocity, h.state.discharge, 1e-9)
    }

    @Test
    fun `width NaN fails with width code`() {
        val h = host()
        inspect(h, b = Double.NaN)
        assertFalse(h.state.resolved)
        assertEquals(CanalFormReason.WIDTH_NAN, h.state.reason)
        assertEquals(CanalFormStage.Failed, h.stage)
    }

    @Test
    fun `width infinities fail with width code`() {
        val hPos = host()
        inspect(hPos, b = Double.POSITIVE_INFINITY)
        assertFalse(hPos.state.resolved)
        assertEquals(CanalFormReason.WIDTH_NAN, hPos.state.reason)
        val hNeg = host()
        inspect(hNeg, b = Double.NEGATIVE_INFINITY)
        assertFalse(hNeg.state.resolved)
        assertEquals(CanalFormReason.WIDTH_NAN, hNeg.state.reason)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, b = -1.0)
        assertEquals(CanalFormReason.WIDTH_NEG, h.state.reason)
    }

    @Test
    fun `negative side slope fails`() {
        val h = host()
        inspect(h, m = -0.5)
        assertEquals(CanalFormReason.SIDE_NEG, h.state.reason)
    }

    @Test
    fun `zero slope fails as non positive`() {
        val h = host()
        inspect(h, i = 0.0)
        assertEquals(CanalFormReason.SLOPE_NON_POSITIVE, h.state.reason)
    }

    @Test
    fun `slope NaN fails`() {
        val h = host()
        inspect(h, i = Double.NaN)
        assertEquals(CanalFormReason.SLOPE_NAN, h.state.reason)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        inspect(h, depth = -0.2)
        assertEquals(CanalFormReason.DEPTH_NEG, h.state.reason)
    }

    @Test
    fun `depth NaN fails`() {
        val h = host()
        inspect(h, depth = Double.NaN)
        assertEquals(CanalFormReason.DEPTH_NAN, h.state.reason)
    }

    @Test
    fun `zero roughness fails as non positive`() {
        val h = host()
        inspect(h, n = 0.0)
        assertEquals(CanalFormReason.ROUGH_NON_POSITIVE, h.state.reason)
    }

    @Test
    fun `roughness NaN fails`() {
        val h = host()
        inspect(h, n = Double.NaN)
        assertEquals(CanalFormReason.ROUGH_NAN, h.state.reason)
    }

    @Test
    fun `zero depth degenerates section`() {
        val h = host()
        inspect(h, depth = 0.0)
        assertEquals(CanalFormReason.DEGENERATE, h.state.reason)
        assertEquals(0.0, h.state.discharge, 0.0)
    }

    @Test
    fun `repeated inspect is idempotent`() {
        val h = host()
        inspect(h)
        val first = h.state
        inspect(h)
        assertEquals(first.area, h.state.area, 1e-12)
        assertEquals(first.discharge, h.state.discharge, 1e-12)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `reset keeps batch stats`() {
        val h = host()
        inspect(h)
        h.dispatch(CanalFormEvent.Reset)
        assertEquals(CanalFormStage.Empty, h.stage)
        assertEquals(1, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `capacity at depth reuses stored geometry`() {
        val h = host()
        inspect(h, depth = 1.0)
        val other = h.capacityAtDepth(2.0)
        assertTrue(other.resolved)
        assertEquals(2.0, other.depth, 1e-12)
        assertTrue(other.discharge > h.state.discharge)
    }

    @Test
    fun `meet target discharge threshold and non positive target`() {
        val h = host()
        inspect(h)
        assertTrue(h.meetsTarget(0.0))
        assertFalse(h.meetsTarget(h.state.discharge + 100.0))
        assertFalse(h.meetsTarget(-1.0))
    }

    @Test
    fun `ratio to target falls back for non positive`() {
        val h = host()
        inspect(h)
        assertEquals(1.0, h.ratioToTarget(h.state.discharge), 1e-9)
        assertEquals(0.0, h.ratioToTarget(0.0), 1e-9)
        assertEquals(0.0, host().ratioToTarget(1.0), 1e-9)
    }

    @Test
    fun `perimeter area ratio unresolved zero`() {
        val h = host()
        inspect(h)
        assertEquals(h.state.wetPerimeter / h.state.area, h.perimeterAreaRatio(), 1e-9)
        assertEquals(0.0, host().perimeterAreaRatio(), 1e-9)
    }

    @Test
    fun `single dimension validators finite and sign`() {
        val h = host()
        assertTrue(h.isWidthValid(1.0))
        assertFalse(h.isWidthValid(Double.NaN))
        assertTrue(h.isSideValid(0.5))
        assertFalse(h.isSlopeValid(0.0))
        assertFalse(h.isRoughValid(0.0))
    }

    @Test
    fun `section compact carries five keys`() {
        val h = host()
        inspect(h)
        val compact = h.sectionCompact()
        assertEquals(5, compact.size)
        assertTrue(compact.containsKey("discharge"))
    }

    @Test
    fun `velocity at radius non positive fallback`() {
        val h = host()
        inspect(h)
        assertTrue(h.velocityAtRadius(1.0) > 0.0)
        assertEquals(0.0, h.velocityAtRadius(-1.0), 1e-9)
    }

    @Test
    fun `discharge at area velocity non positive fallback`() {
        val h = host()
        assertEquals(2.0, h.dischargeAt(2.0, 1.0), 1e-9)
        assertEquals(0.0, h.dischargeAt(0.0, 1.0), 1e-9)
        assertEquals(0.0, h.dischargeAt(2.0, -1.0), 1e-9)
    }

    @Test
    fun `capacity at invalid depth and fresh host empty`() {
        val h = host()
        inspect(h)
        val bad = h.capacityAtDepth(-1.0)
        assertFalse(bad.resolved)
        assertEquals(CanalFormReason.DEPTH_NEG, bad.reason)
        assertTrue(host().capacityAtDepth(1.0).resolved.not())
    }

    @Test
    fun `batch ledger mean failure rate and bucket coverage`() {
        val h = host()
        inspect(h)
        assertEquals(h.state.discharge, h.stats.meanDischarge, 1e-9)
        assertEquals(0.0, h.stats.failureRate, 1e-9)
        assertTrue(h.stats.failureBucketsCovered)
    }
}
