package io.legado.app.core.host.pagefold2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pagefold2Host 折角几何与四态行为契约，全部断言具体数值。
 */
class Pagefold2HostTest {

    private val host = Pagefold2Host()

    @Test
    fun zeroProgressGivesZeroCorner() {
        val r = host.fold(progress = 0, pageWidth = 800, nowMs = 1000L) as FoldResult.Ready
        assertEquals(0, r.foldX)
        assertEquals(0, r.foldY)
        assertEquals(0, r.shadowWidth)
        assertFalse(r.triggered)
    }

    @Test
    fun midProgressGivesQuarterShadow() {
        val r = host.fold(progress = 500, pageWidth = 800, nowMs = 1001L) as FoldResult.Ready
        assertEquals(400, r.foldX)
        assertEquals(300, r.foldY)
        assertEquals(133, r.shadowWidth)
        assertTrue(r.triggered)
    }

    @Test
    fun thresholdBoundaryTriggers() {
        val r = host.fold(progress = 400, pageWidth = 800, nowMs = 1002L) as FoldResult.Ready
        assertEquals(320, r.foldX)
        assertTrue(r.triggered)
    }

    @Test
    fun justBelowThresholdDoesNotTrigger() {
        val r = host.fold(progress = 399, pageWidth = 800, nowMs = 1003L) as FoldResult.Ready
        assertEquals(319, r.foldX)
        assertFalse(r.triggered)
    }

    @Test
    fun fullProgressCoversPage() {
        val r = host.fold(progress = 1000, pageWidth = 800, nowMs = 1004L) as FoldResult.Ready
        assertEquals(800, r.foldX)
        assertEquals(600, r.foldY)
        assertEquals(266, r.shadowWidth)
        assertTrue(r.triggered)
    }

    @Test
    fun negativeProgressIsClampedDegraded() {
        val r = host.fold(progress = -50, pageWidth = 800, nowMs = 1005L) as FoldResult.Degraded
        assertEquals(-50, r.rawProgress)
        assertEquals(0, r.progress)
        assertEquals(50, r.clampedBy)
        assertEquals(0, r.foldX)
        assertFalse(r.triggered)
    }

    @Test
    fun overmaxProgressIsClampedDegraded() {
        val r = host.fold(progress = 1200, pageWidth = 800, nowMs = 1006L) as FoldResult.Degraded
        assertEquals(1000, r.progress)
        assertEquals(200, r.clampedBy)
        assertEquals(800, r.foldX)
        assertTrue(r.triggered)
    }

    @Test
    fun zeroWidthIsEmpty() {
        val r = host.fold(progress = 500, pageWidth = 0, nowMs = 1007L)
        assertTrue(r is FoldResult.Empty)
        assertEquals("fold.width.zero", (r as FoldResult.Empty).reasonKey)
    }

    @Test
    fun negativeWidthIsFailed() {
        val r = host.fold(progress = 500, pageWidth = -4, nowMs = 1008L)
        assertTrue(r is FoldResult.Failed)
        val f = r as FoldResult.Failed
        assertEquals(1, f.code)
        assertEquals("fold.width.negative", f.reasonKey)
    }

    @Test
    fun narrowPageFractionGeometry() {
        val r = host.fold(progress = 1000, pageWidth = 100, nowMs = 1009L) as FoldResult.Ready
        assertEquals(100, r.foldX)
        assertEquals(75, r.foldY)
        assertEquals(33, r.shadowWidth)
    }

    @Test
    fun widePageDoesNotOverflow() {
        val r = host.fold(progress = 1000, pageWidth = 100000, nowMs = 1010L) as FoldResult.Ready
        assertEquals(100000, r.foldX)
        assertEquals(75000, r.foldY)
        assertEquals(33333, r.shadowWidth)
    }

    @Test
    fun shadowBandNeverExceedsCornerX() {
        val r = host.fold(progress = 700, pageWidth = 960, nowMs = 1011L) as FoldResult.Ready
        assertTrue(r.shadowWidth <= r.foldX)
        assertEquals(672, r.foldX)
        assertEquals(224, r.shadowWidth)
    }

    @Test
    fun statsCountersAccumulateByStage() {
        host.fold(progress = 100, pageWidth = 800, nowMs = 1012L)
        host.fold(progress = 2000, pageWidth = 800, nowMs = 1013L)
        host.fold(progress = 100, pageWidth = 0, nowMs = 1014L)
        host.fold(progress = 100, pageWidth = -1, nowMs = 1015L)
        assertEquals(4, host.stats.eventTotal)
        assertEquals(1, host.stats.readyCount)
        assertEquals(1, host.stats.degradedCount)
        assertEquals(1, host.stats.emptyCount)
        assertEquals(1, host.stats.failedCount)
    }

    @Test
    fun lastMsRecordsIncomingClock() {
        host.fold(progress = 10, pageWidth = 800, nowMs = 7777L)
        assertEquals(7777L, host.stats.lastMs)
    }

    @Test
    fun maxProgressTracksClampedValue() {
        host.fold(progress = 300, pageWidth = 800, nowMs = 1016L)
        host.fold(progress = 900, pageWidth = 800, nowMs = 1017L)
        assertEquals(900, host.stats.maxProgress)
    }

    @Test
    fun avgShadowWidthDividesOnlyAfterSamples() {
        assertEquals(0, host.stats.avgShadowWidth())
        host.fold(progress = 600, pageWidth = 600, nowMs = 1018L)
        assertEquals(120, host.stats.avgShadowWidth())
    }
}
