package io.legado.app.core.host.slipcasetab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 扣手位契约：中心坐标、居中判定、指宽达标与越界/非法边界，逐项断言数值。
 */
class SlipcasetabHostTest {

    private val host = SlipcasetabHost()

    @Test
    fun negativeTabTopFails() {
        val r = host.resolve(SlipcasetabInput(-1, 20, 300, 24, 0L))
        assertTrue(r is SlipcasetabResult.Failed)
        assertEquals(1, (r as SlipcasetabResult.Failed).code)
        assertEquals("slipcase.tab.illegal_tab", r.reasonKey)
    }

    @Test
    fun negativeTabHeightFails() {
        val r = host.resolve(SlipcasetabInput(140, -1, 300, 24, 0L))
        assertTrue(r is SlipcasetabResult.Failed)
        assertEquals(1, (r as SlipcasetabResult.Failed).code)
    }

    @Test
    fun negativeCaseHeightFails() {
        val r = host.resolve(SlipcasetabInput(140, 20, -1, 24, 0L))
        assertTrue(r is SlipcasetabResult.Failed)
        assertEquals(2, (r as SlipcasetabResult.Failed).code)
        assertEquals("slipcase.tab.illegal_case", r.reasonKey)
    }

    @Test
    fun negativeFingerWidthFails() {
        val r = host.resolve(SlipcasetabInput(140, 20, 300, -1, 0L))
        assertTrue(r is SlipcasetabResult.Failed)
        assertEquals(2, (r as SlipcasetabResult.Failed).code)
    }

    @Test
    fun zeroCaseHeightIsEmpty() {
        val r = host.resolve(SlipcasetabInput(140, 20, 0, 24, 0L))
        assertTrue(r is SlipcasetabResult.Empty)
        assertEquals("slipcase.tab.no_case", (r as SlipcasetabResult.Empty).reasonKey)
    }

    @Test
    fun centeredTabWithEnoughFinger() {
        val r = host.resolve(SlipcasetabInput(140, 20, 300, 24, 0L)) as SlipcasetabResult.Ready
        assertEquals(150, r.centerY)
        assertTrue(r.centered)
        assertTrue(r.enoughFinger)
        assertFalse(r.needWiden)
    }

    @Test
    fun offCenterTabIsNotCentered() {
        val r = host.resolve(SlipcasetabInput(100, 20, 300, 24, 0L)) as SlipcasetabResult.Ready
        assertEquals(110, r.centerY)
        assertFalse(r.centered)
        assertTrue(r.enoughFinger)
    }

    @Test
    fun centerToleranceHoldsWithinTwoUnits() {
        assertTrue(host.isCentered(150, 300))
        assertTrue(host.isCentered(151, 300))
        assertTrue(host.isCentered(152, 300))
        assertFalse(host.isCentered(153, 300))
    }

    @Test
    fun narrowFingerNeedsWiden() {
        val r = host.resolve(SlipcasetabInput(140, 20, 300, 18, 0L)) as SlipcasetabResult.Ready
        assertTrue(r.centered)
        assertFalse(r.enoughFinger)
        assertTrue(r.needWiden)
    }

    @Test
    fun fingerWidthAtThresholdIsEnough() {
        val r = host.resolve(SlipcasetabInput(140, 20, 300, 20, 0L)) as SlipcasetabResult.Ready
        assertTrue(r.enoughFinger)
        assertFalse(r.needWiden)
    }

    @Test
    fun tabOverhangingCaseIsDegraded() {
        val r = host.resolve(SlipcasetabInput(290, 20, 300, 24, 0L))
        assertTrue(r is SlipcasetabResult.Degraded)
        val d = r as SlipcasetabResult.Degraded
        assertEquals(300, d.centerY)
        assertEquals("slipcase.tab.overhang", d.reasonKey)
    }

    @Test
    fun centerYComputesTopPlusHalfHeight() {
        assertEquals(150, host.centerY(140, 20))
        assertEquals(0, host.centerY(-1, 20))
        assertEquals(0, host.centerY(140, -1))
        assertEquals(150, host.centerY(145, 10))
    }

    @Test
    fun isCenteredGuardsZeroCase() {
        assertFalse(host.isCentered(150, 0))
        assertFalse(host.isCentered(150, -1))
        assertTrue(host.isCentered(150, 300))
    }

    @Test
    fun absDiffComputesNonNegativeDelta() {
        assertEquals(0, host.absDiff(150, 150))
        assertEquals(40, host.absDiff(110, 150))
        assertEquals(40, host.absDiff(150, 110))
    }

    @Test
    fun centerHeadroomCountsBeyondTolerance() {
        assertEquals(0, host.centerHeadroom(150, 300))
        assertEquals(38, host.centerHeadroom(110, 300))
        assertEquals(0, host.centerHeadroom(110, 0))
    }

    @Test
    fun statsCountCenteredAndWiden() {
        val r = host.resolve(SlipcasetabInput(140, 20, 300, 18, 0L))
        val s = SlipcasetabStats.of(r)
        assertEquals(1, s.readyCount)
        assertEquals(1, s.centeredCount)
        assertEquals(1, s.widenCount)
        assertEquals("Ready", SlipcasetabStats.stateOf(r))
    }

    @Test
    fun statsMergeSumsCenteredAndWiden() {
        val a = SlipcasetabStats(readyCount = 1, centeredCount = 1, widenCount = 0)
        val b = SlipcasetabStats(degradedCount = 1)
        val m = SlipcasetabStats.merge(a, b)
        assertEquals(2, m.total)
        assertEquals(1, m.centeredCount)
        assertEquals(0, m.widenCount)
    }
}
