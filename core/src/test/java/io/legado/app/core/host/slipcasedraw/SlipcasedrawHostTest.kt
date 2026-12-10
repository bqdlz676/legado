package io.legado.app.core.host.slipcasedraw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 函套抽拉契约：抽出比例、书名露出、剩余厚与空态/非法边界，逐项断言数值。
 */
class SlipcasedrawHostTest {

    private val host = SlipcasedrawHost()

    @Test
    fun negativeThicknessFails() {
        val r = host.resolve(SlipcasedrawInput(-1, 50, 0L))
        assertTrue(r is SlipcasedrawResult.Failed)
        assertEquals(1, (r as SlipcasedrawResult.Failed).code)
        assertEquals("slipcase.draw.illegal_thickness", r.reasonKey)
    }

    @Test
    fun negativeDistanceFails() {
        val r = host.resolve(SlipcasedrawInput(100, -1, 0L))
        assertTrue(r is SlipcasedrawResult.Failed)
        assertEquals(2, (r as SlipcasedrawResult.Failed).code)
        assertEquals("slipcase.draw.illegal_distance", r.reasonKey)
    }

    @Test
    fun zeroThicknessIsEmpty() {
        val r = host.resolve(SlipcasedrawInput(0, 0, 0L))
        assertTrue(r is SlipcasedrawResult.Empty)
        assertEquals("slipcase.draw.no_book", (r as SlipcasedrawResult.Empty).reasonKey)
    }

    @Test
    fun zeroDistanceStaysClosedReady() {
        val r = host.resolve(SlipcasedrawInput(100, 0, 0L)) as SlipcasedrawResult.Ready
        assertEquals(0, r.ratioMilli)
        assertFalse(r.titleRevealed)
        assertEquals(100, r.remainingThickness)
        assertEquals(0, r.drawnDistance)
    }

    @Test
    fun halfDrawKeepsBookCovered() {
        val r = host.resolve(SlipcasedrawInput(100, 50, 0L)) as SlipcasedrawResult.Ready
        assertEquals(500, r.ratioMilli)
        assertFalse(r.titleRevealed)
        assertEquals(50, r.remainingThickness)
    }

    @Test
    fun thresholdBoundaryDoesNotRevealTitle() {
        val r = host.resolve(SlipcasedrawInput(100, 60, 0L)) as SlipcasedrawResult.Ready
        assertEquals(600, r.ratioMilli)
        assertFalse(r.titleRevealed)
        assertEquals(40, r.remainingThickness)
    }

    @Test
    fun aboveThresholdRevealsTitle() {
        val r = host.resolve(SlipcasedrawInput(100, 70, 0L)) as SlipcasedrawResult.Ready
        assertEquals(700, r.ratioMilli)
        assertTrue(r.titleRevealed)
        assertEquals(30, r.remainingThickness)
    }

    @Test
    fun fullDrawEmptiesRemaining() {
        val r = host.resolve(SlipcasedrawInput(100, 100, 0L)) as SlipcasedrawResult.Ready
        assertEquals(1000, r.ratioMilli)
        assertTrue(r.titleRevealed)
        assertEquals(0, r.remainingThickness)
    }

    @Test
    fun overdrawnIsDegradedClampedFull() {
        val r = host.resolve(SlipcasedrawInput(100, 120, 0L))
        assertTrue(r is SlipcasedrawResult.Degraded)
        val d = r as SlipcasedrawResult.Degraded
        assertEquals(1000, d.ratioMilli)
        assertEquals(0, d.remainingThickness)
        assertEquals("slipcase.draw.overdrawn", d.reasonKey)
    }

    @Test
    fun ratioMilliGuardsInvalidInput() {
        assertEquals(0, host.ratioMilli(0, 50))
        assertEquals(0, host.ratioMilli(100, -1))
        assertEquals(0, host.ratioMilli(100, 120))
        assertEquals(500, host.ratioMilli(100, 50))
    }

    @Test
    fun titleRevealedStrictAboveThreshold() {
        assertFalse(host.titleRevealed(600))
        assertTrue(host.titleRevealed(601))
        assertTrue(host.titleRevealed(1000))
        assertFalse(host.titleRevealed(-1))
        assertFalse(host.titleRevealed(1001))
    }

    @Test
    fun remainingThicknessGuardsInvalidInput() {
        assertEquals(0, host.remainingThickness(0, 50))
        assertEquals(0, host.remainingThickness(100, -1))
        assertEquals(0, host.remainingThickness(100, 120))
        assertEquals(30, host.remainingThickness(100, 70))
    }

    @Test
    fun clampDrawnCapsAtTotal() {
        assertEquals(100, host.clampDrawn(100, 120))
        assertEquals(0, host.clampDrawn(100, -1))
        assertEquals(50, host.clampDrawn(100, 50))
        assertEquals(0, host.clampDrawn(0, 50))
    }

    @Test
    fun revealHeadroomCountsToThreshold() {
        assertEquals(300, host.revealHeadroom(300))
        assertEquals(0, host.revealHeadroom(600))
        assertEquals(0, host.revealHeadroom(700))
        assertEquals(0, host.revealHeadroom(-1))
    }

    @Test
    fun statsCountReadyAndAccumulateRatio() {
        val r = host.resolve(SlipcasedrawInput(100, 70, 0L))
        val s = SlipcasedrawStats.of(r)
        assertEquals(1, s.readyCount)
        assertEquals(700, s.ratioTotal)
        assertEquals(30, s.remainingTotal)
        assertEquals(1, s.revealedCount)
        assertEquals("Ready", SlipcasedrawStats.stateOf(r))
    }

    @Test
    fun statsMergeSumsRatioAndRemaining() {
        val a = SlipcasedrawStats(readyCount = 1, ratioTotal = 700, remainingTotal = 30, revealedCount = 1)
        val b = SlipcasedrawStats(degradedCount = 1, ratioTotal = 1000, remainingTotal = 0)
        val m = SlipcasedrawStats.merge(a, b)
        assertEquals(2, m.total)
        assertEquals(1700, m.ratioTotal)
        assertEquals(30, m.remainingTotal)
        assertEquals(1, m.revealedCount)
    }
}
