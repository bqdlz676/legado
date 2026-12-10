package io.legado.app.core.host.slipcasefit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 函套合套契约：长余、高余、换套判定与超尺寸/非法边界，逐项断言数值。
 */
class SlipcasefitHostTest {

    private val host = SlipcasefitHost()

    @Test
    fun negativeBookLengthFails() {
        val r = host.resolve(SlipcasefitInput(-1, 300, 210, 310, 0L))
        assertTrue(r is SlipcasefitResult.Failed)
        assertEquals(1, (r as SlipcasefitResult.Failed).code)
        assertEquals("slipcase.fit.illegal_book", r.reasonKey)
    }

    @Test
    fun negativeBookHeightFails() {
        val r = host.resolve(SlipcasefitInput(200, -1, 210, 310, 0L))
        assertTrue(r is SlipcasefitResult.Failed)
        assertEquals(1, (r as SlipcasefitResult.Failed).code)
    }

    @Test
    fun negativeCavityFails() {
        val r = host.resolve(SlipcasefitInput(200, 300, -1, 310, 0L))
        assertTrue(r is SlipcasefitResult.Failed)
        assertEquals(2, (r as SlipcasefitResult.Failed).code)
        assertEquals("slipcase.fit.illegal_cavity", r.reasonKey)
    }

    @Test
    fun zeroCavityLengthFailsBadCavity() {
        val r = host.resolve(SlipcasefitInput(200, 300, 0, 310, 0L))
        assertTrue(r is SlipcasefitResult.Failed)
        assertEquals(3, (r as SlipcasefitResult.Failed).code)
        assertEquals("slipcase.fit.bad_cavity", r.reasonKey)
    }

    @Test
    fun zeroCavityHeightFailsBadCavity() {
        val r = host.resolve(SlipcasefitInput(200, 300, 210, 0, 0L))
        assertTrue(r is SlipcasefitResult.Failed)
        assertEquals(3, (r as SlipcasefitResult.Failed).code)
    }

    @Test
    fun zeroBookSizeIsEmpty() {
        val r = host.resolve(SlipcasefitInput(0, 300, 210, 310, 0L))
        assertTrue(r is SlipcasefitResult.Empty)
        assertEquals("slipcase.fit.no_book", (r as SlipcasefitResult.Empty).reasonKey)
    }

    @Test
    fun roomyFitNeedsNoSwap() {
        val r = host.resolve(SlipcasefitInput(200, 300, 210, 310, 0L)) as SlipcasefitResult.Ready
        assertEquals(10, r.lengthGap)
        assertEquals(10, r.heightGap)
        assertFalse(r.needSwap)
        assertEquals(10, r.minGap)
    }

    @Test
    fun tightLengthGapTriggersSwap() {
        val r = host.resolve(SlipcasefitInput(200, 300, 201, 305, 0L)) as SlipcasefitResult.Ready
        assertEquals(1, r.lengthGap)
        assertEquals(5, r.heightGap)
        assertTrue(r.needSwap)
        assertEquals(1, r.minGap)
    }

    @Test
    fun bothAxesTightTriggerSwap() {
        val r = host.resolve(SlipcasefitInput(200, 300, 201, 301, 0L)) as SlipcasefitResult.Ready
        assertTrue(r.needSwap)
        assertEquals(1, r.minGap)
    }

    @Test
    fun bookLongerThanCavityIsDegraded() {
        val r = host.resolve(SlipcasefitInput(200, 300, 199, 300, 0L))
        assertTrue(r is SlipcasefitResult.Degraded)
        val d = r as SlipcasefitResult.Degraded
        assertEquals(-1, d.lengthGap)
        assertEquals(0, d.heightGap)
        assertEquals("slipcase.fit.oversize", d.reasonKey)
    }

    @Test
    fun bookTallerThanCavityIsDegraded() {
        val r = host.resolve(SlipcasefitInput(200, 300, 210, 299, 0L))
        assertTrue(r is SlipcasefitResult.Degraded)
        val d = r as SlipcasefitResult.Degraded
        assertEquals(10, d.lengthGap)
        assertEquals(-1, d.heightGap)
    }

    @Test
    fun gapSubtractsCavityMinusBook() {
        assertEquals(10, host.gap(210, 200))
        assertEquals(0, host.gap(-1, 200))
        assertEquals(0, host.gap(210, -1))
        assertEquals(-5, host.gap(195, 200))
    }

    @Test
    fun needSwapReactsToGapThreshold() {
        assertTrue(host.needSwap(-1, 5))
        assertFalse(host.needSwap(2, 2))
        assertTrue(host.needSwap(1, 5))
        assertFalse(host.needSwap(5, 5))
    }

    @Test
    fun minGapPicksSmallerAxis() {
        assertEquals(3, host.minGap(3, 5))
        assertEquals(3, host.minGap(5, 3))
        assertEquals(-1, host.minGap(-1, 4))
    }

    @Test
    fun isRoomyRequiresBothAxes() {
        assertTrue(host.isRoomy(10, 10))
        assertTrue(host.isRoomy(5, 5))
        assertFalse(host.isRoomy(4, 10))
        assertFalse(host.isRoomy(-1, 10))
    }

    @Test
    fun overshootCountsExcessOnly() {
        assertEquals(10, host.overshoot(200, 210))
        assertEquals(0, host.overshoot(200, 200))
        assertEquals(0, host.overshoot(-1, 200))
        assertEquals(0, host.overshoot(200, -1))
    }

    @Test
    fun statsCountReadyAndSwap() {
        val r = host.resolve(SlipcasefitInput(200, 300, 201, 305, 0L))
        val s = SlipcasefitStats.of(r)
        assertEquals(1, s.readyCount)
        assertEquals(6, s.gapTotal)
        assertEquals(1, s.swapCount)
        assertEquals("Ready", SlipcasefitStats.stateOf(r))
    }

    @Test
    fun statsMergeSumsGapAndSwap() {
        val a = SlipcasefitStats(readyCount = 1, gapTotal = 20, swapCount = 0)
        val b = SlipcasefitStats(degradedCount = 1, gapTotal = -1)
        val m = SlipcasefitStats.merge(a, b)
        assertEquals(2, m.total)
        assertEquals(19, m.gapTotal)
        assertEquals(0, m.swapCount)
    }
}
