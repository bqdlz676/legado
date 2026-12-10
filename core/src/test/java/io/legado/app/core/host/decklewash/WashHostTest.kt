package io.legado.app.core.host.decklewash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WashHostTest {

    private val host = WashHost()

    private fun readyProfile(washCount: Int, colorDiff: Int, nowMs: Long = 1700000000000L): WashProfile {
        val state = host.evaluate(washCount, colorDiff, nowMs)
        assertTrue(state is WashState.Ready)
        return (state as WashState.Ready).profile
    }

    @Test
    fun readyComputesCumulativeAndSuggested() {
        val profile = readyProfile(washCount = 2, colorDiff = 100)
        assertEquals(200, profile.cumulativeDiff)
        assertFalse(profile.needStop)
        assertEquals(6, profile.suggestedCount)
    }

    @Test
    fun cumulativeClampedToThousandAndStop() {
        val state = host.evaluate(washCount = 20, colorDiff = 100, nowMs = 1L)
        val profile = (state as WashState.Ready).profile
        assertEquals(1000, profile.cumulativeDiff)
        assertTrue(profile.needStop)
        assertEquals(0, profile.suggestedCount)
    }

    @Test
    fun boundaryEightHundredFortyDoesNotStop() {
        val state = host.evaluate(washCount = 8, colorDiff = 105, nowMs = 1L)
        assertTrue(state is WashState.Degraded)
        val profile = (state as WashState.Degraded).profile
        assertEquals(840, profile.cumulativeDiff)
        assertFalse(profile.needStop)
    }

    @Test
    fun aboveStopThresholdMarksStop() {
        val state = host.evaluate(washCount = 8, colorDiff = 106, nowMs = 1L)
        val profile = (state as WashState.Ready).profile
        assertEquals(848, profile.cumulativeDiff)
        assertTrue(profile.needStop)
    }

    @Test
    fun degradedWhenApproachingStop() {
        val state = host.evaluate(washCount = 8, colorDiff = 100, nowMs = 1L)
        assertTrue(state is WashState.Degraded)
        assertEquals("approachingStop", (state as WashState.Degraded).reason)
        assertEquals(800, state.profile.cumulativeDiff)
    }

    @Test
    fun emptyWhenNoWashAndNoDiff() {
        val state = host.evaluate(washCount = 0, colorDiff = 0, nowMs = 1L)
        assertTrue(state is WashState.Empty)
    }

    @Test
    fun failedWhenWashCountNegative() {
        val state = host.evaluate(washCount = -1, colorDiff = 100, nowMs = 1L)
        assertTrue(state is WashState.Failed)
        assertEquals("washCount<0", (state as WashState.Failed).reason)
    }

    @Test
    fun failedWhenColorDiffNegative() {
        val state = host.evaluate(washCount = 3, colorDiff = -5, nowMs = 1L)
        assertTrue(state is WashState.Failed)
        assertEquals("colorDiff<0", (state as WashState.Failed).reason)
    }

    @Test
    fun zeroColorDiffSuggestsZeroWithoutDivision() {
        val profile = readyProfile(washCount = 5, colorDiff = 0)
        assertEquals(0, profile.cumulativeDiff)
        assertEquals(0, profile.suggestedCount)
        assertFalse(profile.needStop)
    }

    @Test
    fun nowMsPassedThrough() {
        val profile = readyProfile(washCount = 2, colorDiff = 100, nowMs = 1735000000000L)
        assertEquals(1735000000000L, profile.atMs)
    }

    @Test
    fun zeroWashWithDiffKeepsSuggested() {
        val profile = readyProfile(washCount = 0, colorDiff = 50)
        assertEquals(0, profile.cumulativeDiff)
        assertEquals(16, profile.suggestedCount)
    }

    @Test
    fun sevenHundredIsReadyBoundary() {
        val profile = readyProfile(washCount = 7, colorDiff = 100)
        assertEquals(700, profile.cumulativeDiff)
        assertFalse(profile.needStop)
    }

    @Test
    fun statsRecordStateCounts() {
        val stats = WashStats()
        stats.record(host.evaluate(2, 100, 1L))
        stats.record(host.evaluate(8, 100, 1L))
        stats.record(host.evaluate(0, 0, 1L))
        stats.record(host.evaluate(-1, 100, 1L))
        assertEquals(1, stats.readyCount())
        assertEquals(1, stats.degradedCount())
        assertEquals(1, stats.emptyCount())
        assertEquals(1, stats.failedCount())
    }

    @Test
    fun statsStopCountsOnlyStopProfiles() {
        val stats = WashStats()
        stats.record(host.evaluate(2, 100, 1L))
        stats.record(host.evaluate(20, 100, 1L))
        assertEquals(1, stats.stopCount())
    }

    @Test
    fun statsSuggestedAndCumulativeTotals() {
        val stats = WashStats()
        stats.record(host.evaluate(2, 100, 1L))
        stats.record(host.evaluate(0, 50, 1L))
        assertEquals(22, stats.suggestedTotal())
        assertEquals(200, stats.cumulativeTotal())
        assertEquals(100, stats.averageCumulative())
    }

    @Test
    fun statsFreshValuesAreZeroWithoutDivisionByZero() {
        val stats = WashStats()
        assertEquals(0, stats.averageCumulative())
        assertEquals(0, stats.cumulativeTotal())
        assertEquals(0, stats.suggestedTotal())
        assertEquals(0, stats.stopCount())
    }

    @Test
    fun thresholdsAreEightHundredFortyAndSevenHundred() {
        assertEquals(840, host.stopThreshold())
        assertEquals(700, host.warnThreshold())
    }

    @Test
    fun snapshotCarriesAllCounters() {
        val stats = WashStats()
        stats.record(host.evaluate(2, 100, 1L))
        val snapshot = stats.snapshot()
        assertEquals(1, snapshot.ready)
        assertEquals(200, snapshot.cumulativeTotal)
        assertEquals(6, snapshot.suggestedTotal)
        assertEquals(200, snapshot.averageCumulative)
    }

    // 对账 · 降级件仍计入轮廓条数并累计累计色差与建议次数。
    @Test
    fun `degraded profile counts toward profiled and totals`() {
        val stats = WashStats()
        stats.record(host.evaluate(8, 100, 1L))
        stats.record(host.evaluate(2, 100, 1L))
        assertEquals(2, stats.profiledCount())
        assertEquals(1000, stats.cumulativeTotal())
        assertEquals(6, stats.suggestedTotal())
    }

    // 对账 · 已停洗件优先停洗、不再进接近降级；停洗标记进停洗计数。
    @Test
    fun `stopped profile stays ready and counts stop`() {
        val stats = WashStats()
        val state = host.evaluate(20, 100, 1L)
        assertTrue(state is WashState.Ready)
        assertTrue((state as WashState.Ready).profile.needStop)
        stats.record(state)
        assertEquals(1, stats.stopCount())
    }
}
