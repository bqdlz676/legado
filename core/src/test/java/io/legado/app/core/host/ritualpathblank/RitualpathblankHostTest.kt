package io.legado.app.core.host.ritualpathblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底纯 JVM 单测：六类边界输入各回确定对象，断言不出 null、不出 NaN、不抛异常。
 * 覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态、折算归属。
 */
class RitualpathblankHostTest {

    private fun host() = RitualpathblankHost()

    private fun resolve(h: RitualpathblankHost, width: Double, depth: Double, alcove: Double) {
        h.dispatch(BlankEvent.Resolve(width = width, depth = depth, alcove = alcove, nowMs = 0L))
    }

    @Test
    fun `initial state fallback unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BlankStage.Fallback, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `empty hall returns empty hall case`() {
        val h = host()
        resolve(h, 0.0, 0.0, 0.0)
        assertEquals(BlankCase.EMPTY_HALL, h.state.case)
        assertEquals(0.0, h.state.safeWidth, 1e-9)
        assertEquals(0.0, h.state.safeDepth, 1e-9)
        assertEquals(0.0, h.state.safeAlcove, 1e-9)
        assertEquals(0.0, h.state.normalizedArea, 1e-9)
        assertFalse(h.state.resolved)
        assertEquals(1, h.stats.emptyHallCount)
    }

    @Test
    fun `zero alcove with dimensions returns zero alcove case`() {
        val h = host()
        resolve(h, 10.0, 6.0, 0.0)
        assertEquals(BlankCase.ZERO_ALCOVE, h.state.case)
        assertEquals(10.0, h.state.safeWidth, 1e-9)
        assertEquals(6.0, h.state.safeDepth, 1e-9)
        assertEquals(0.0, h.state.safeAlcove, 1e-9)
        assertEquals(60.0, h.state.normalizedArea, 1e-9)
        assertEquals(1, h.stats.zeroAlcoveCount)
    }

    @Test
    fun `negative width clamps to zero`() {
        val h = host()
        resolve(h, -3.0, 6.0, 4.0)
        assertEquals(BlankCase.NEGATIVE_WIDTH, h.state.case)
        assertEquals(0.0, h.state.safeWidth, 1e-9)
        assertEquals(6.0, h.state.safeDepth, 1e-9)
        assertEquals(1, h.stats.negativeCount)
    }

    @Test
    fun `negative depth clamps to zero`() {
        val h = host()
        resolve(h, 10.0, -2.0, 4.0)
        assertEquals(BlankCase.NEGATIVE_DEPTH, h.state.case)
        assertEquals(0.0, h.state.safeDepth, 1e-9)
    }

    @Test
    fun `negative alcove clamps to zero`() {
        val h = host()
        resolve(h, 10.0, 6.0, -1.0)
        assertEquals(BlankCase.NEGATIVE_ALCOVE, h.state.case)
        assertEquals(0.0, h.state.safeAlcove, 1e-9)
    }

    @Test
    fun `all nan returns all nan case with zeroed safe values`() {
        val h = host()
        resolve(h, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankCase.ALL_NAN, h.state.case)
        assertEquals(0.0, h.state.safeWidth, 1e-9)
        assertEquals(0.0, h.state.safeDepth, 1e-9)
        assertEquals(0.0, h.state.safeAlcove, 1e-9)
        assertEquals(0.0, h.state.normalizedArea, 1e-9)
        assertFalse(h.state.safeWidth.isNaN())
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `partial nan returns partial nan case`() {
        val h = host()
        resolve(h, Double.NaN, 6.0, 4.0)
        assertEquals(BlankCase.PARTIAL_NAN, h.state.case)
        assertEquals(0.0, h.state.safeWidth, 1e-9)
        assertEquals(6.0, h.state.safeDepth, 1e-9)
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `huge dimension caps at upper bound`() {
        val h = host()
        resolve(h, 2e9, 6.0, 4.0)
        assertEquals(BlankCase.HUGE, h.state.case)
        assertEquals(RitualpathblankHost.HUGE_CAP, h.state.safeWidth, 1e-9)
        assertEquals(1, h.stats.hugeCount)
    }

    @Test
    fun `infinite dimension degrades to huge case`() {
        val h = host()
        resolve(h, Double.POSITIVE_INFINITY, 6.0, 4.0)
        assertEquals(BlankCase.HUGE, h.state.case)
        assertEquals(RitualpathblankHost.HUGE_CAP, h.state.safeWidth, 1e-9)
        assertFalse(h.state.safeWidth.isInfinite())
    }

    @Test
    fun `tiny positive dimension falls tiny case`() {
        val h = host()
        resolve(h, 1e-7, 6.0, 4.0)
        assertEquals(BlankCase.TINY, h.state.case)
        assertEquals(1e-7, h.state.safeWidth, 1e-12)
        assertEquals(1, h.stats.tinyCount)
    }

    @Test
    fun `normal dimensions resolve ready`() {
        val h = host()
        resolve(h, 10.0, 6.0, 4.0)
        assertEquals(BlankCase.NORMAL, h.state.case)
        assertTrue(h.state.resolved)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(60.0, h.state.normalizedArea, 1e-9)
        assertEquals(1, h.stats.normalCount)
    }

    @Test
    fun `outcome fields are never null or nan`() {
        val h = host()
        resolve(h, Double.NaN, -1.0, 2e9)
        assertFalse(h.state.safeWidth.isNaN())
        assertFalse(h.state.safeDepth.isNaN())
        assertFalse(h.state.safeAlcove.isNaN())
        assertFalse(h.state.normalizedArea.isNaN())
        assertTrue(h.state.note.isNotEmpty())
    }

    @Test
    fun `repeated resolve is idempotent on outcome`() {
        val h = host()
        resolve(h, 10.0, 6.0, 4.0)
        val first = h.state
        resolve(h, 10.0, 6.0, 4.0)
        assertEquals(first, h.state)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        resolve(h, 10.0, 6.0, 4.0)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals(BlankStage.Fallback, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.normalCount)
    }

    @Test
    fun `fallback count excludes normal`() {
        val h = host()
        resolve(h, 10.0, 6.0, 4.0)
        resolve(h, 0.0, 0.0, 0.0)
        resolve(h, -1.0, 6.0, 4.0)
        assertEquals(1, h.stats.normalCount)
        assertEquals(2, h.stats.fallbackCount)
    }

    @Test
    fun `stats accumulate across mixed cases`() {
        val h = host()
        resolve(h, 0.0, 0.0, 0.0)
        resolve(h, 10.0, 6.0, 0.0)
        resolve(h, 2e9, 6.0, 4.0)
        resolve(h, 1e-7, 6.0, 4.0)
        assertEquals(1, h.stats.emptyHallCount)
        assertEquals(1, h.stats.zeroAlcoveCount)
        assertEquals(1, h.stats.hugeCount)
        assertEquals(1, h.stats.tinyCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        resolve(h, 10.0, 6.0, 4.0)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["normalCount"])
        assertEquals(0, snap["emptyHallCount"])
        assertEquals(0, snap["fallbackCount"])
    }

    @Test
    fun `accessors expose safe derived values`() {
        val h = host()
        resolve(h, 10.0, 6.0, 4.0)
        assertEquals(60.0, h.normalizedArea(), 1e-9)
        assertEquals(4, h.safeAlcoveInt())
        assertEquals(15.0, h.areaPerAlcove(), 1e-9)
        assertEquals(0, h.caseCode())
        assertTrue(h.caseLabel().isNotEmpty())
        assertFalse(h.isFallback())
        assertEquals(0.0, h.fallbackRate(), 1e-9)
    }

    @Test
    fun `normal one zhang boundary stays normal`() {
        val h = host()
        resolve(h, 1.0, 1.0, 1.0)
        assertEquals(BlankCase.NORMAL, h.state.case)
        assertEquals(1.0, h.state.normalizedArea, 1e-9)
    }

    @Test
    fun `zero dimension with positive alcove falls zero dim case`() {
        val h = host()
        resolve(h, 0.0, 6.0, 4.0)
        assertEquals(BlankCase.ZERO_DIM, h.state.case)
        assertFalse(h.state.case == BlankCase.TINY)
        assertEquals(0.0, h.state.safeWidth, 1e-9)
        assertEquals(1, h.stats.zeroDimCount)
    }
}
