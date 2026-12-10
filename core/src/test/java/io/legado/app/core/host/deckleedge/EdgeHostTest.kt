package io.legado.app.core.host.deckleedge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeHostTest {

    private val host = EdgeHost()

    private fun readyProfile(depth: Int, pageHeight: Int, nowMs: Long = 1700000000000L): EdgeProfile {
        val state = host.evaluate(depth, pageHeight, nowMs)
        assertTrue(state is EdgeState.Ready)
        return (state as EdgeState.Ready).profile
    }

    @Test
    fun readyBasicComputesSampling() {
        val profile = readyProfile(depth = 60, pageHeight = 960)
        assertEquals(32, profile.samplePoints)
        assertEquals(30, profile.peakSpacing)
        assertFalse(profile.limitNeeded)
    }

    @Test
    fun limitNeededWhenDepthExceedsTwelfth() {
        val profile = readyProfile(depth = 90, pageHeight = 960)
        assertTrue(profile.limitNeeded)
    }

    @Test
    fun limitBoundaryEqualDoesNotTrigger() {
        val equal = readyProfile(depth = 10, pageHeight = 120)
        assertFalse(equal.limitNeeded)
    }

    @Test
    fun limitBoundaryOneOverTriggers() {
        val over = readyProfile(depth = 11, pageHeight = 120)
        assertTrue(over.limitNeeded)
    }

    @Test
    fun emptyWhenDepthZero() {
        val state = host.evaluate(depth = 0, pageHeight = 960, nowMs = 1L)
        assertTrue(state is EdgeState.Empty)
    }

    @Test
    fun failedWhenPageHeightZero() {
        val state = host.evaluate(depth = 60, pageHeight = 0, nowMs = 1L)
        assertTrue(state is EdgeState.Failed)
        assertEquals("pageHeight<=0", (state as EdgeState.Failed).reason)
    }

    @Test
    fun failedWhenPageHeightNegative() {
        val state = host.evaluate(depth = 60, pageHeight = -10, nowMs = 1L)
        assertTrue(state is EdgeState.Failed)
    }

    @Test
    fun failedWhenDepthNegative() {
        val state = host.evaluate(depth = -3, pageHeight = 960, nowMs = 1L)
        assertTrue(state is EdgeState.Failed)
        assertEquals("depth<0", (state as EdgeState.Failed).reason)
    }

    @Test
    fun degradedWhenDepthExceedsPageHeight() {
        val state = host.evaluate(depth = 2000, pageHeight = 960, nowMs = 1L)
        assertTrue(state is EdgeState.Degraded)
        assertEquals("depth>pageHeight", (state as EdgeState.Degraded).reason)
    }

    @Test
    fun smallPageHeightUsesFixedSamplePoints() {
        val profile = readyProfile(depth = 4, pageHeight = 20)
        assertEquals(4, profile.samplePoints)
        assertEquals(5, profile.peakSpacing)
    }

    @Test
    fun depthEqualToPageHeightIsReady() {
        val state = host.evaluate(depth = 960, pageHeight = 960, nowMs = 1L)
        assertTrue(state is EdgeState.Ready)
        assertTrue((state as EdgeState.Ready).profile.limitNeeded)
    }

    @Test
    fun pageHeightFortyFormulaPoints() {
        val profile = readyProfile(depth = 10, pageHeight = 40)
        assertEquals(9, profile.samplePoints)
        assertEquals(4, profile.peakSpacing)
    }

    @Test
    fun nowMsPassedThrough() {
        val profile = readyProfile(depth = 60, pageHeight = 960, nowMs = 1735000000000L)
        assertEquals(1735000000000L, profile.atMs)
    }

    @Test
    fun limitThresholdHelperDividesByTwelve() {
        assertEquals(80, host.limitThreshold(960))
        assertEquals(0, host.limitThreshold(0))
        assertEquals(0, host.limitThreshold(-5))
    }

    @Test
    fun statsRecordStateCounts() {
        val stats = EdgeStats()
        stats.record(host.evaluate(60, 960, 1L))
        stats.record(host.evaluate(2000, 960, 1L))
        stats.record(host.evaluate(0, 960, 1L))
        stats.record(host.evaluate(60, 0, 1L))
        assertEquals(1, stats.readyCount())
        assertEquals(1, stats.degradedCount())
        assertEquals(1, stats.emptyCount())
        assertEquals(1, stats.failedCount())
    }

    @Test
    fun statsLimitedCountsOnlyFlaggedProfiles() {
        val stats = EdgeStats()
        stats.record(host.evaluate(60, 960, 1L))
        stats.record(host.evaluate(90, 960, 1L))
        assertEquals(1, stats.limitedCount())
    }

    @Test
    fun statsAverageSpacingAcrossProfiled() {
        val stats = EdgeStats()
        stats.record(host.evaluate(60, 960, 1L))
        stats.record(host.evaluate(90, 480, 1L))
        assertEquals(2, stats.profiledCount())
        assertEquals(27, stats.averageSpacing())
    }

    @Test
    fun statsFreshAverageIsZeroWithoutDivisionByZero() {
        val stats = EdgeStats()
        assertEquals(0, stats.averageSpacing())
        assertEquals(0, stats.averageSamplePoints())
        assertEquals(0, stats.samplePointTotal())
        assertEquals(0, stats.spacingTotal())
    }

    @Test
    fun snapshotCarriesAllCounters() {
        val stats = EdgeStats()
        stats.record(host.evaluate(60, 960, 1L))
        val snapshot = stats.snapshot()
        assertEquals(1, snapshot.ready)
        assertEquals(32, snapshot.samplePointTotal)
        assertEquals(30, snapshot.spacingTotal)
        assertEquals(30, snapshot.averageSpacing)
        assertEquals(32, snapshot.averageSamplePoints)
    }

    // 对账 · 页高三十九低于四十档，固定四点、间距取整数商。
    @Test
    fun `pageHeightThirtyNine uses fixed points`() {
        val profile = readyProfile(depth = 4, pageHeight = 39)
        assertEquals(4, profile.samplePoints)
        assertEquals(9, profile.peakSpacing)
    }

    // 对账 · 降级件仍计入轮廓条数，其限深标记同样进限深计数。
    @Test
    fun `degraded profile counts toward profiled and limited`() {
        val stats = EdgeStats()
        val state = host.evaluate(2000, 960, 1L)
        assertTrue(state is EdgeState.Degraded)
        assertTrue((state as EdgeState.Degraded).profile.limitNeeded)
        stats.record(state)
        assertEquals(1, stats.profiledCount())
        assertEquals(1, stats.limitedCount())
    }
}
