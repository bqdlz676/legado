package io.legado.app.core.host.mercscale

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 比例尺换算契约：每像素米数、可视跨度、整刻度档位与非法输入逐项断言。
 * 全部数值为整数口径；断言只对本包算出口径，不依赖浮点参考值。
 */
class MercscaleHostTest {

    private val host = MercscaleHost()
    private val stamp = 1733548800000L

    @Test
    fun readyZoom16BaselineDpi() {
        val r = host.calculate(MercscaleInput(16, 96, 360, stamp))
        assertTrue(r is MercscaleResult.Ready)
        val ready = r as MercscaleResult.Ready
        assertEquals(2L, ready.metersPerPixel)
        assertEquals(200, ready.barMeters)
        assertEquals(100L, ready.barPx)
        assertEquals(720L, ready.viewSpanMeters)
    }

    @Test
    fun readyZoom16HighDpi() {
        val r = host.calculate(MercscaleInput(16, 120, 360, stamp))
        val ready = r as MercscaleResult.Ready
        assertEquals(1L, ready.metersPerPixel)
        assertEquals(100, ready.barMeters)
        assertEquals(100L, ready.barPx)
        assertEquals(360L, ready.viewSpanMeters)
    }

    @Test
    fun readyZoom0GroundResolution() {
        val r = host.calculate(MercscaleInput(0, 96, 360, stamp))
        val ready = r as MercscaleResult.Ready
        assertEquals(156543L, ready.metersPerPixel)
        assertEquals(500, ready.barMeters)
        assertEquals(0L, ready.barPx)
        assertEquals(56_355_480L, ready.viewSpanMeters)
    }

    @Test
    fun readyZoom10SpanAndBar() {
        val r = host.calculate(MercscaleInput(10, 96, 360, stamp))
        val ready = r as MercscaleResult.Ready
        assertEquals(153L, ready.metersPerPixel)
        assertEquals(55_080L, ready.viewSpanMeters)
        assertEquals(500, ready.barMeters)
        assertEquals(3L, ready.barPx)
    }

    @Test
    fun invalidZoomNegativeFails() {
        val r = host.calculate(MercscaleInput(-1, 96, 360, stamp))
        assertTrue(r is MercscaleResult.Failed)
        assertEquals(1, (r as MercscaleResult.Failed).code)
    }

    @Test
    fun invalidZoomOver20Fails() {
        val r = host.calculate(MercscaleInput(21, 96, 360, stamp))
        assertTrue(r is MercscaleResult.Failed)
        assertEquals(1, (r as MercscaleResult.Failed).code)
    }

    @Test
    fun invalidDpiZeroFails() {
        val r = host.calculate(MercscaleInput(16, 0, 360, stamp))
        assertTrue(r is MercscaleResult.Failed)
        assertEquals(2, (r as MercscaleResult.Failed).code)
    }

    @Test
    fun invalidDpiNegativeFails() {
        val r = host.calculate(MercscaleInput(16, -5, 360, stamp))
        assertTrue(r is MercscaleResult.Failed)
        assertEquals(2, (r as MercscaleResult.Failed).code)
    }

    @Test
    fun invalidWidthZeroFails() {
        val r = host.calculate(MercscaleInput(16, 96, 0, stamp))
        assertTrue(r is MercscaleResult.Failed)
        assertEquals(3, (r as MercscaleResult.Failed).code)
    }

    @Test
    fun invalidWidthNegativeFails() {
        val r = host.calculate(MercscaleInput(16, 96, -3, stamp))
        assertTrue(r is MercscaleResult.Failed)
        assertEquals(3, (r as MercscaleResult.Failed).code)
    }

    @Test
    fun narrowSpanDegrades() {
        val r = host.calculate(MercscaleInput(19, 96, 360, stamp))
        assertTrue(r is MercscaleResult.Degraded)
        val degraded = r as MercscaleResult.Degraded
        assertEquals("merc.scale.narrow_span", degraded.reasonKey)
        assertEquals("merc.scale.sug_zoom_in", degraded.suggestionKey)
    }

    @Test
    fun nowMsEchoedBackThroughResult() {
        val r = host.calculate(MercscaleInput(16, 96, 360, stamp))
        assertEquals(stamp, host.snapshotMs(r))
        assertEquals(stamp, (r as MercscaleResult.Ready).nowMs)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val ready = host.calculate(MercscaleInput(16, 96, 360, stamp))
        val failed = host.calculate(MercscaleInput(16, 0, 360, stamp))
        assertEquals("merc.scale.ok_title", host.reasonOf(ready))
        assertEquals("merc.scale.dpi_non_positive", host.reasonOf(failed))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val ready = host.calculate(MercscaleInput(16, 96, 360, stamp))
        val failed = host.calculate(MercscaleInput(16, 96, 0, stamp))
        assertEquals("merc.scale.sug_none", host.suggestionOf(ready))
        assertEquals("merc.scale.sug_check_width", host.suggestionOf(failed))
    }

    @Test
    fun statsOfMapsReadyAndFailed() {
        val ready = host.calculate(MercscaleInput(16, 96, 360, stamp))
        val failed = host.calculate(MercscaleInput(-1, 96, 360, stamp))
        assertEquals(1, MercscaleStats.of(ready).readyCount)
        assertEquals(1, MercscaleStats.of(failed).failedCount)
        assertEquals("Ready", MercscaleStats.stateOf(ready))
        assertEquals("Failed", MercscaleStats.stateOf(failed))
    }

    @Test
    fun equatorZoom0ResolutionMatchesRoundedConstant() {
        val r = host.calculate(MercscaleInput(0, 96, 1, stamp))
        val ready = r as MercscaleResult.Ready
        assertEquals(156543L, ready.metersPerPixel)
        assertEquals(156543L, ready.viewSpanMeters)
    }

    @Test
    fun barCandidateNearestToTargetMeters() {
        val r = host.calculate(MercscaleInput(16, 96, 360, stamp))
        val ready = r as MercscaleResult.Ready
        assertTrue(ready.barMeters == 100 || ready.barMeters == 200 || ready.barMeters == 500)
        assertEquals(200, ready.barMeters)
    }

    @Test
    fun barPxGuardedAgainstZeroResolution() {
        val r = host.calculate(MercscaleInput(0, 96, 360, stamp))
        val ready = r as MercscaleResult.Ready
        assertTrue(ready.barPx >= 0L)
        assertEquals(0L, ready.barPx)
    }
}
