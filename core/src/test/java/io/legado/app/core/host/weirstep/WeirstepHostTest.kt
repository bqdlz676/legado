package io.legado.app.core.host.weirstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 水位五阶归级纯 JVM 单测：边界内、边界外、等值归属、非法入参逐条锁死。
 */
class WeirstepHostTest {

    private fun host() = WeirstepHost()

    private fun inspect(h: WeirstepHost, level: Double, bounds: List<Double> = WeirstepHost.DEFAULT_BOUNDS) {
        h.dispatch(WeirStepEvent.Inspect(level, bounds, 0L))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(WeirStepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `lowest band maps to dry tier`() {
        val h = host()
        inspect(h, 0.5)
        assertEquals(0, h.state.tierIndex)
        assertEquals("枯水阶", h.state.tierName)
    }

    @Test
    fun `second band maps to low tier`() {
        val h = host()
        inspect(h, 1.5)
        assertEquals(1, h.state.tierIndex)
    }

    @Test
    fun `middle band maps to normal tier`() {
        val h = host()
        inspect(h, 2.5)
        assertEquals(2, h.state.tierIndex)
    }

    @Test
    fun `fourth band maps to high tier`() {
        val h = host()
        inspect(h, 3.5)
        assertEquals(3, h.state.tierIndex)
    }

    @Test
    fun `above last bound maps to flood tier`() {
        val h = host()
        inspect(h, 5.0)
        assertEquals(4, h.state.tierIndex)
    }

    @Test
    fun `equality at first bound belongs to upper tier`() {
        val h = host()
        inspect(h, 1.0)
        assertEquals(1, h.state.tierIndex)
    }

    @Test
    fun `equality at second bound belongs to upper tier`() {
        val h = host()
        inspect(h, 2.0)
        assertEquals(2, h.state.tierIndex)
    }

    @Test
    fun `equality at third bound belongs to upper tier`() {
        val h = host()
        inspect(h, 3.0)
        assertEquals(3, h.state.tierIndex)
    }

    @Test
    fun `equality at last bound belongs to flood tier`() {
        val h = host()
        inspect(h, 4.0)
        assertEquals(4, h.state.tierIndex)
    }

    @Test
    fun `NaN level fails`() {
        val h = host()
        inspect(h, Double.NaN)
        assertEquals(WeirStepReason.LEVEL_NAN, h.state.reason)
        assertEquals(-1, h.state.tierIndex)
    }

    @Test
    fun `infinite level fails`() {
        val h = host()
        inspect(h, Double.POSITIVE_INFINITY)
        assertEquals(WeirStepReason.LEVEL_INFINITE, h.state.reason)
    }

    @Test
    fun `wrong bounds count fails`() {
        val h = host()
        inspect(h, 2.0, listOf(1.0, 2.0, 3.0))
        assertEquals(WeirStepReason.BOUNDS_COUNT, h.state.reason)
    }

    @Test
    fun `unsorted bounds fail`() {
        val h = host()
        inspect(h, 2.0, listOf(1.0, 3.0, 2.0, 4.0))
        assertEquals(WeirStepReason.BOUNDS_NOT_SORTED, h.state.reason)
    }

    @Test
    fun `duplicate bounds fail`() {
        val h = host()
        inspect(h, 2.0, listOf(1.0, 2.0, 2.0, 4.0))
        assertEquals(WeirStepReason.BOUNDS_DUP, h.state.reason)
    }

    @Test
    fun `NaN bounds fail`() {
        val h = host()
        inspect(h, 2.0, listOf(1.0, Double.NaN, 3.0, 4.0))
        assertEquals(WeirStepReason.BOUNDS_NAN, h.state.reason)
    }

    @Test
    fun `default bounds path resolves`() {
        val h = host()
        h.classifyWithDefaults(2.5)
        assertTrue(h.state.resolved)
        assertEquals(2, h.state.tierIndex)
    }

    @Test
    fun `repeated inspect is idempotent`() {
        val h = host()
        inspect(h, 2.5)
        val first = h.state.tierIndex
        inspect(h, 2.5)
        assertEquals(first, h.state.tierIndex)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `reset keeps batch stats`() {
        val h = host()
        inspect(h, 2.5)
        h.dispatch(WeirStepEvent.Reset)
        assertEquals(WeirStepStage.Empty, h.stage)
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `stats tally per tier`() {
        val h = host()
        inspect(h, 0.5)
        inspect(h, 2.5)
        inspect(h, 2.5)
        inspect(h, 5.0)
        assertEquals(1, h.stats.countDry)
        assertEquals(2, h.stats.countNormal)
        assertEquals(1, h.stats.countFlood)
        assertEquals(0.5, h.stats.ratioOf(2), 1e-9)
    }

    @Test
    fun `rangeOf 首尾阶取无穷哨兵`() {
        val h = host()
        val (lo, hi) = h.rangeOf(0)
        assertTrue(lo.isInfinite() && lo < 0.0)
        val (_, topHi) = h.rangeOf(4)
        assertTrue(topHi.isInfinite() && topHi > 0.0)
    }

    @Test
    fun `shiftTier 夹回五阶区间`() {
        val h = host()
        assertEquals(0, h.shiftTier(0, -1))
        assertEquals(4, h.shiftTier(4, 1))
        assertEquals(5, h.shiftTier(5, 0))
    }

    @Test
    fun `adjacent tiers 首尾侧回负一`() {
        val h = host()
        assertEquals(-1 to 1, h.adjacentTiers(0))
        assertEquals(3 to -1, h.adjacentTiers(4))
    }

    @Test
    fun `空批非法与成功占比归零`() {
        val empty = host()
        assertEquals(0.0, empty.invalidRatio(), 1e-9)
        assertEquals(0.0, empty.readyRatio(), 1e-9)
    }

    @Test
    fun `recent tiers non positive n returns empty`() {
        val h = host()
        inspect(h, 2.5)
        assertTrue(h.recentTiers(0).isEmpty())
    }
}
