package io.legado.app.core.host.bmkgap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 让位几何契约：插槽序号、指示线、撑开区间、边缘滚动，逐项断言数值。
 */
class BmkgapHostTest {

    private val host = BmkgapHost()

    @Test
    fun zeroItemHeightFails() {
        val r = host.resolve(BmkgapInput(50, 0, 4, 0, 600), 10)
        assertTrue(r is BmkgapResult.Failed)
        assertEquals(1, (r as BmkgapResult.Failed).code)
    }

    @Test
    fun zeroViewportFails() {
        assertTrue(host.resolve(BmkgapInput(50, 40, 4, 0, 0), 10) is BmkgapResult.Failed)
    }

    @Test
    fun negativeGapFails() {
        val r = host.resolve(BmkgapInput(50, 40, -1, 0, 600), 10)
        assertTrue(r is BmkgapResult.Failed)
        assertEquals(2, (r as BmkgapResult.Failed).code)
    }

    @Test
    fun noItemIsEmptyState() {
        val r = host.resolve(BmkgapInput(50, 40, 4, 0, 600), 0)
        assertTrue(r is BmkgapResult.Empty)
        assertEquals("bmk.gap.no_item", (r as BmkgapResult.Empty).reasonKey)
    }

    @Test
    fun fingerAtTopGivesFirstGap() {
        val r = host.resolve(BmkgapInput(10, 40, 4, 0, 600), 20) as BmkgapResult.Ready
        assertEquals(0, r.gapIndex)
        assertEquals(0, r.lineY)
        assertEquals(-40, r.openTop)
        assertEquals(40, r.openBottom)
    }

    @Test
    fun scrollTopShiftsContentCoordinate() {
        val r = host.resolve(BmkgapInput(50, 40, 4, 88, 600), 20) as BmkgapResult.Ready
        assertEquals(3, r.gapIndex)
        assertEquals(44, r.lineY)
    }

    @Test
    fun indexClampedAtListEnd() {
        val r = host.resolve(BmkgapInput(5000, 40, 4, 0, 600), 5) as BmkgapResult.Ready
        assertEquals(5, r.gapIndex)
    }

    @Test
    fun shortContentIsDegraded() {
        val r = host.resolve(BmkgapInput(50, 40, 4, 0, 600), 3)
        assertTrue(r is BmkgapResult.Degraded)
        assertEquals("bmk.gap.short_content", (r as BmkgapResult.Degraded).reasonKey)
    }

    @Test
    fun bottomEdgeTriggersDownScroll() {
        val r = host.resolve(BmkgapInput(620, 40, 4, 0, 600), 40) as BmkgapResult.Ready
        assertTrue(r.needScroll)
        assertEquals(r.lineY - 560, r.scrollBy)
    }

    @Test
    fun topEdgeTriggersUpScroll() {
        val r = host.resolve(BmkgapInput(-20, 40, 4, 30, 600), 40) as BmkgapResult.Ready
        assertTrue(r.needScroll)
        assertTrue(r.scrollBy < 0)
    }

    @Test
    fun edgeHotZoneGivesNegativeStepNearTop() {
        val e = host.edge(fingerY = 20, viewportHeight = 600, hotZone = 100, maxStep = 20, atTop = false, atBottom = false)
        assertTrue(e.inHotZone)
        assertEquals(-16, e.scrollPerFrame)
    }

    @Test
    fun edgeAtBoundaryGivesZeroStep() {
        val e = host.edge(fingerY = 20, viewportHeight = 600, hotZone = 100, maxStep = 20, atTop = true, atBottom = false)
        assertFalse(e.inHotZone)
        assertEquals(0, e.scrollPerFrame)
    }

    @Test
    fun contentHeightSubtractsTrailingGap() {
        assertEquals(216, host.contentHeight(5, 40, 4))
        assertEquals(0, host.contentHeight(0, 40, 4))
        assertEquals(0, host.contentHeight(5, 0, 4))
    }

    @Test
    fun finalIndexMatchesResolveGap() {
        val input = BmkgapInput(210, 40, 4, 40, 600)
        val r = host.resolve(input, 20) as BmkgapResult.Ready
        assertEquals(r.gapIndex, host.finalIndex(input, 20))
    }
}
