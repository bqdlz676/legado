package io.legado.app.core.host.pageslap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PageslapHost 合并判定、目标页与节流剩余契约，全部断言具体数值。
 */
class PageslapHostTest {

    private val host = PageslapHost()
    private val nowMs = 3000L

    @Test
    fun singleSlapDoesNotMergeAndGoesNextPage() {
        val r = host.slap(currentPage = 3, consecutiveCount = 1, intervalMs = 100L, lastEventMs = 2900L, nowMs = nowMs) as SlapResult.Ready
        assertFalse(r.merged)
        assertEquals(4, r.mergedTarget)
        assertEquals(300L, r.throttleRemainMs)
    }

    @Test
    fun quickDoubleSlapMergesToCombinedTarget() {
        val r = host.slap(currentPage = 3, consecutiveCount = 2, intervalMs = 100L, lastEventMs = 2900L, nowMs = nowMs) as SlapResult.Ready
        assertTrue(r.merged)
        assertEquals(5, r.mergedTarget)
        assertEquals(300L, r.throttleRemainMs)
    }

    @Test
    fun slowDoubleSlapDoesNotMerge() {
        val r = host.slap(currentPage = 3, consecutiveCount = 2, intervalMs = 300L, lastEventMs = 2900L, nowMs = nowMs) as SlapResult.Ready
        assertFalse(r.merged)
        assertEquals(4, r.mergedTarget)
    }

    @Test
    fun intervalBoundaryMerges() {
        val r = host.slap(currentPage = 7, consecutiveCount = 3, intervalMs = 250L, lastEventMs = 2900L, nowMs = nowMs) as SlapResult.Ready
        assertTrue(r.merged)
        assertEquals(10, r.mergedTarget)
    }

    @Test
    fun intervalJustOverBoundaryDoesNotMerge() {
        val r = host.slap(currentPage = 7, consecutiveCount = 2, intervalMs = 251L, lastEventMs = 2900L, nowMs = nowMs) as SlapResult.Ready
        assertFalse(r.merged)
        assertEquals(8, r.mergedTarget)
    }

    @Test
    fun zeroCountIsEmpty() {
        val r = host.slap(currentPage = 3, consecutiveCount = 0, intervalMs = 100L, lastEventMs = 2900L, nowMs = nowMs)
        assertTrue(r is SlapResult.Empty)
        assertEquals("slap.count.none", (r as SlapResult.Empty).reasonKey)
    }

    @Test
    fun negativeCountIsFailed() {
        val r = host.slap(currentPage = 3, consecutiveCount = -1, intervalMs = 100L, lastEventMs = 2900L, nowMs = nowMs)
        assertTrue(r is SlapResult.Failed)
        assertEquals(4, (r as SlapResult.Failed).code)
    }

    @Test
    fun negativePageIsFailed() {
        val r = host.slap(currentPage = -1, consecutiveCount = 2, intervalMs = 100L, lastEventMs = 2900L, nowMs = nowMs)
        assertTrue(r is SlapResult.Failed)
        assertEquals(1, (r as SlapResult.Failed).code)
    }

    @Test
    fun negativeIntervalIsFailed() {
        val r = host.slap(currentPage = 3, consecutiveCount = 2, intervalMs = -1L, lastEventMs = 2900L, nowMs = nowMs)
        assertTrue(r is SlapResult.Failed)
        assertEquals(2, (r as SlapResult.Failed).code)
    }

    @Test
    fun backwardClockIsFailed() {
        val r = host.slap(currentPage = 3, consecutiveCount = 2, intervalMs = 100L, lastEventMs = 3100L, nowMs = nowMs)
        assertTrue(r is SlapResult.Failed)
        assertEquals(3, (r as SlapResult.Failed).code)
    }

    @Test
    fun throttleRemainReachesZeroAtWindowEdge() {
        val edge = host.slap(currentPage = 1, consecutiveCount = 1, intervalMs = 50L, lastEventMs = 2600L, nowMs = nowMs) as SlapResult.Ready
        assertEquals(0L, edge.throttleRemainMs)
        val late = host.slap(currentPage = 1, consecutiveCount = 1, intervalMs = 50L, lastEventMs = 2500L, nowMs = nowMs) as SlapResult.Ready
        assertEquals(0L, late.throttleRemainMs)
    }

    @Test
    fun overmaxCountIsClampedDegraded() {
        val r = host.slap(currentPage = 5, consecutiveCount = 150, intervalMs = 100L, lastEventMs = 2900L, nowMs = nowMs) as SlapResult.Degraded
        assertEquals(150, r.rawCount)
        assertEquals(100, r.consecutiveCount)
        assertEquals(50, r.clampedBy)
        assertTrue(r.merged)
        assertEquals(105, r.mergedTarget)
    }

    @Test
    fun mergedAndThrottledCountersTrack() {
        host.slap(currentPage = 0, consecutiveCount = 2, intervalMs = 100L, lastEventMs = 2950L, nowMs = nowMs)
        host.slap(currentPage = 2, consecutiveCount = 1, intervalMs = 100L, lastEventMs = 2000L, nowMs = nowMs)
        assertEquals(1, host.stats.mergedCount)
        assertEquals(1, host.stats.throttledCount)
    }

    @Test
    fun statsCountersAccumulateByStage() {
        host.slap(currentPage = 0, consecutiveCount = 1, intervalMs = 100L, lastEventMs = 2900L, nowMs = nowMs)
        host.slap(currentPage = 0, consecutiveCount = 200, intervalMs = 100L, lastEventMs = 2900L, nowMs = nowMs)
        host.slap(currentPage = 0, consecutiveCount = 0, intervalMs = 100L, lastEventMs = 2900L, nowMs = nowMs)
        host.slap(currentPage = -2, consecutiveCount = 1, intervalMs = 100L, lastEventMs = 2900L, nowMs = nowMs)
        assertEquals(4, host.stats.eventTotal)
        assertEquals(1, host.stats.readyCount)
        assertEquals(1, host.stats.degradedCount)
        assertEquals(1, host.stats.emptyCount)
        assertEquals(1, host.stats.failedCount)
    }

    @Test
    fun averageIntervalDividesOnlyAfterSamples() {
        assertEquals(0L, host.stats.avgIntervalMs())
        host.slap(currentPage = 0, consecutiveCount = 1, intervalMs = 200L, lastEventMs = 2900L, nowMs = nowMs)
        assertEquals(200L, host.stats.avgIntervalMs())
    }

    @Test
    fun lastMsRecordsIncomingClock() {
        host.slap(currentPage = 0, consecutiveCount = 1, intervalMs = 10L, lastEventMs = 3000L, nowMs = 9999L)
        assertEquals(9999L, host.stats.lastMs)
    }
}
