package io.legado.app.core.host.warpcheckblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 案面兜底纯 JVM 单测：六种异常输入各钉死归因与确定兜底对象。
 * 覆盖正常、空面、零厚、负值、NaN、极巨、极微、确定性、幂等与复位；全程不抛异常。
 */
class WarpcheckblankHostTest {

    private fun host() = WarpcheckblankHost()

    private fun probe(h: WarpcheckblankHost, length: Double, width: Double, thick: Double, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Probe(lengthMm = length, widthMm = width, thickMm = thick, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and not recovered`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertFalse(h.state.recovered)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `normal input resolves ready`() {
        val h = host()
        probe(h, 1200.0, 600.0, 25.0)
        assertTrue(h.state.resolved)
        assertTrue(h.state.recovered)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals(BlankStage.Ready, h.stage)
        assertFalse(h.state.safeDefaults)
    }

    @Test
    fun `empty surface both zero`() {
        val h = host()
        probe(h, 0.0, 0.0, 25.0)
        assertEquals(BlankReason.EMPTY_SURFACE, h.state.reason)
        assertEquals(BlankStage.Blank, h.stage)
        assertEquals(WarpcheckblankHost.CODE_EMPTY_SURFACE, h.reasonCode)
    }

    @Test
    fun `empty surface length zero width nonzero`() {
        val h = host()
        probe(h, 0.0, 600.0, 25.0)
        assertEquals(BlankReason.EMPTY_SURFACE, h.state.reason)
    }

    @Test
    fun `zero thick recorded separately`() {
        val h = host()
        probe(h, 1200.0, 600.0, 0.0)
        assertEquals(BlankReason.ZERO_THICK, h.state.reason)
        assertEquals(WarpcheckblankHost.CODE_ZERO_THICK, h.reasonCode)
        assertEquals(1, h.stats.zeroThickCount)
    }

    @Test
    fun `negative length falls negative reason`() {
        val h = host()
        probe(h, -1200.0, 600.0, 25.0)
        assertEquals(BlankReason.NEGATIVE_LENGTH, h.state.reason)
        assertEquals(WarpcheckblankHost.CODE_NEGATIVE, h.reasonCode)
    }

    @Test
    fun `negative width also falls negative reason`() {
        val h = host()
        probe(h, 1200.0, -60.0, 25.0)
        assertEquals(BlankReason.NEGATIVE_LENGTH, h.state.reason)
        assertEquals(1, h.stats.negativeCount)
    }

    @Test
    fun `all nan intercepted before zero and negative`() {
        val h = host()
        probe(h, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankReason.ALL_NAN, h.state.reason)
        assertEquals(WarpcheckblankHost.CODE_NAN, h.reasonCode)
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `partial nan still treated as all nan`() {
        val h = host()
        probe(h, Double.NaN, 600.0, 25.0)
        assertEquals(BlankReason.ALL_NAN, h.state.reason)
    }

    @Test
    fun `oversize length recorded`() {
        val h = host()
        probe(h, 6000.0, 600.0, 25.0)
        assertEquals(BlankReason.OVERSIZE, h.state.reason)
        assertEquals(WarpcheckblankHost.CODE_OVERSIZE, h.reasonCode)
    }

    @Test
    fun `oversize thick recorded`() {
        val h = host()
        probe(h, 1200.0, 600.0, 250.0)
        assertEquals(BlankReason.OVERSIZE, h.state.reason)
        assertEquals(1, h.stats.oversizeCount)
    }

    @Test
    fun `tiny length below lower limit`() {
        val h = host()
        probe(h, 0.5, 600.0, 25.0)
        assertEquals(BlankReason.TINY, h.state.reason)
        assertEquals(WarpcheckblankHost.CODE_TINY, h.reasonCode)
    }

    @Test
    fun `tiny thick below lower limit`() {
        val h = host()
        probe(h, 1200.0, 600.0, 0.4)
        assertEquals(BlankReason.TINY, h.state.reason)
        assertEquals(1, h.stats.tinyCount)
    }

    @Test
    fun `blank resolution has no null fields`() {
        val h = host()
        probe(h, 0.0, 0.0, 0.0)
        assertNotNull(h.state.messageKey)
        assertNotNull(h.state.adviceKey)
        assertNotNull(h.state.caseLabel)
        assertNotNull(h.state.fallbackLengthMm)
        assertNotNull(h.state.fallbackWidthMm)
        assertNotNull(h.state.fallbackThickMm)
    }

    @Test
    fun `fallback defaults are deterministic across probes`() {
        val h = host()
        probe(h, 0.0, 0.0, 0.0)
        val first = Triple(h.state.fallbackLengthMm, h.state.fallbackWidthMm, h.state.fallbackThickMm)
        probe(h, Double.NaN, Double.NaN, Double.NaN)
        val second = Triple(h.state.fallbackLengthMm, h.state.fallbackWidthMm, h.state.fallbackThickMm)
        assertEquals(first, second)
        assertEquals(1200.0, first.first, 1e-9)
        assertEquals(600.0, first.second, 1e-9)
        assertEquals(25.0, first.third, 1e-9)
    }

    @Test
    fun `blank state recovered but not resolved with safe defaults`() {
        val h = host()
        probe(h, -1.0, 600.0, 25.0)
        assertTrue(h.state.recovered)
        assertFalse(h.state.resolved)
        assertTrue(h.state.safeDefaults)
    }

    @Test
    fun `idempotent repeated probe keeps same reason`() {
        val h = host()
        probe(h, 1200.0, 600.0, 25.0)
        val first = h.state.reason
        probe(h, 1200.0, 600.0, 25.0)
        assertEquals(first, h.state.reason)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `reset clears state but retains stats`() {
        val h = host()
        probe(h, 1200.0, 600.0, 25.0)
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage)
        assertFalse(h.state.resolved)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    // 主路径：三围恰为下限 1.0 等号，不判极微，正常就绪。
    @Test
    fun `lower bound equal dimensions ready`() {
        val h = host()
        probe(h, 1.0, 1.0, 1.0)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
    }

    // 边界：三围恰为上限 5000 / 2000 / 200 等号，不判极巨，正常就绪。
    @Test
    fun `upper bound equal dimensions ready`() {
        val h = host()
        probe(h, WarpcheckblankHost.MAX_LENGTH_MM, WarpcheckblankHost.MAX_WIDTH_MM, WarpcheckblankHost.MAX_THICK_MM)
        assertTrue(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
    }
}
