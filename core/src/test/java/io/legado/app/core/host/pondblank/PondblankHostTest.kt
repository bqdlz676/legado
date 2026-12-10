package io.legado.app.core.host.pondblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 病态断面兜底纯 JVM 单测：六类输入各成确定对象，不出 null/NaN/无穷，不崩。
 */
class PondblankHostTest {

    private fun host() = PondblankHost()

    private fun inspect(
        h: PondblankHost,
        width: Double? = 2.0,
        depth: Double? = 1.0,
        slope: Double? = 0.0004,
        area: Double? = 3.0,
        leakage: Double? = 0.1,
    ) {
        h.dispatch(PondBlankEvent.Inspect(PondBlankInput(width, depth, slope, area, leakage), 0L))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BlankKind.NORMAL, h.state.kind)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `normal input keeps values and ready reason`() {
        val h = host()
        inspect(h)
        assertEquals(BlankKind.NORMAL, h.state.kind)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals(2.0, h.state.safeWidth, 1e-12)
        assertEquals(1.0, h.state.safeDepth, 1e-12)
        assertFalse(h.state.fallbackUsed)
    }

    @Test
    fun `empty section returns zero sentinels`() {
        val h = host()
        inspect(h, width = null, depth = null, slope = null, area = null, leakage = null)
        assertEquals(BlankKind.EMPTY_SECTION, h.state.kind)
        assertFalse(h.state.resolved)
        assertEquals(0.0, h.state.safeWidth, 0.0)
        assertEquals(0.0, h.state.safeSlope, 0.0)
    }

    @Test
    fun `zero slope raised to minimum slope`() {
        val h = host()
        inspect(h, slope = 0.0)
        assertEquals(BlankKind.ZERO_SLOPE, h.state.kind)
        assertEquals(PondblankHost.SLOPE_MIN, h.state.safeSlope, 1e-12)
    }

    @Test
    fun `negative width recovered by absolute value`() {
        val h = host()
        inspect(h, width = -2.0)
        assertEquals(BlankKind.NEGATIVE_WIDTH, h.state.kind)
        assertEquals(2.0, h.state.safeWidth, 1e-12)
        assertTrue(h.state.fallbackUsed)
    }

    @Test
    fun `negative depth falls into negative width kind`() {
        val h = host()
        inspect(h, depth = -1.0)
        assertEquals(BlankKind.NEGATIVE_WIDTH, h.state.kind)
        assertEquals(1.0, h.state.safeDepth, 1e-12)
    }

    @Test
    fun `all NaN returns zero sentinels`() {
        val h = host()
        inspect(h, width = Double.NaN, depth = Double.NaN, slope = Double.NaN, area = Double.NaN, leakage = Double.NaN)
        assertEquals(BlankKind.ALL_NAN, h.state.kind)
        assertEquals(0.0, h.state.safeArea, 0.0)
    }

    @Test
    fun `huge value clamped to cap`() {
        val h = host()
        inspect(h, width = 2.0e12)
        assertEquals(BlankKind.HUGE_VALUE, h.state.kind)
        assertEquals(PondblankHost.HUGE_CAP, h.state.safeWidth, 1e-12)
    }

    @Test
    fun `tiny value raised to minimum`() {
        val h = host()
        inspect(h, area = 1.0e-12)
        assertEquals(BlankKind.TINY_VALUE, h.state.kind)
        assertEquals(PondblankHost.TINY_MIN, h.state.safeArea, 1e-12)
    }

    @Test
    fun `outcome fields are all finite`() {
        val h = host()
        inspect(h, width = Double.NaN, depth = Double.POSITIVE_INFINITY, slope = -0.0, area = 1.0e15, leakage = 2.0)
        assertTrue(h.state.safeWidth.isFinite())
        assertTrue(h.state.safeDepth.isFinite())
        assertTrue(h.state.safeSlope.isFinite())
        assertTrue(h.state.safeArea.isFinite())
        assertTrue(h.state.safeLeakage.isFinite())
    }

    @Test
    fun `leakage above one clamps to one`() {
        val h = host()
        inspect(h, leakage = 1.5)
        assertEquals(1.0, h.state.safeLeakage, 1e-12)
    }

    @Test
    fun `null mixed with valid value is not empty section`() {
        val h = host()
        inspect(h, width = null, depth = 1.0, slope = 0.0004, area = null, leakage = null)
        assertFalse(h.state.kind == BlankKind.EMPTY_SECTION)
        assertEquals(1.0, h.state.safeDepth, 1e-12)
    }

    @Test
    fun `huge takes precedence over tiny`() {
        val h = host()
        inspect(h, width = 2.0e12, area = 1.0e-12)
        assertEquals(BlankKind.HUGE_VALUE, h.state.kind)
    }

    @Test
    fun `repeated inspect is idempotent`() {
        val h = host()
        inspect(h, width = -3.0)
        val first = h.state.safeWidth
        inspect(h, width = -3.0)
        assertEquals(first, h.state.safeWidth, 1e-12)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `reset keeps batch stats`() {
        val h = host()
        inspect(h)
        h.dispatch(PondBlankEvent.Reset)
        assertEquals(PondBlankStage.Empty, h.stage)
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `stats tally by kind`() {
        val h = host()
        inspect(h)
        inspect(h, slope = 0.0)
        inspect(h, width = null, depth = null, slope = null, area = null, leakage = null)
        inspect(h, width = -1.0)
        assertEquals(1, h.stats.normalCount)
        assertEquals(1, h.stats.zeroSlopeCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.negWidthCount)
    }

    @Test
    fun `plausibility and finite flags`() {
        val h = host()
        inspect(h)
        assertTrue(h.allFinite())
        assertTrue(h.leakageValid())
        assertFalse(h.hasIssue())
        assertFalse(h.recovered())
        assertTrue(h.allPlausible())

        val neg = host()
        inspect(neg, width = -2.0)
        assertTrue(neg.hasIssue())
        assertTrue(neg.recovered())
        assertEquals(neg.state.kind.ordinal, neg.reasonCode)
    }

    @Test
    fun `describe summary sanitize`() {
        val h = host()
        inspect(h)
        assertTrue(h.describe().contains("宽 2.0"))
        val summary = h.safeSummary()
        assertEquals(setOf("width", "depth", "slope", "area", "leakage"), summary.keys)
        assertEquals(0.0, h.sanitizeLinear(null), 1e-12)
        assertEquals(3.0, h.sanitizeLinear(-3.0), 1e-12)
    }
}
