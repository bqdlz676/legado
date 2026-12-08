package io.legado.app.core.host.decklerough

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoughHostTest {

    private val host = RoughHost()

    private fun readyProfile(roughness: Int, thickness: Int, nowMs: Long = 1700000000000L): RoughProfile {
        val state = host.evaluate(roughness, thickness, nowMs)
        assertTrue(state is RoughState.Ready)
        return (state as RoughState.Ready).profile
    }

    @Test
    fun readyComputesThreadsAndHandfeel() {
        val profile = readyProfile(roughness = 300, thickness = 20)
        assertEquals(40, profile.fuzzThreads)
        assertFalse(profile.fiberExposed)
        assertEquals(700, profile.handfeel)
    }

    @Test
    fun fiberExposedAboveSevenHundred() {
        val profile = readyProfile(roughness = 701, thickness = 20)
        assertTrue(profile.fiberExposed)
        assertEquals(80, profile.fuzzThreads)
        assertEquals(299, profile.handfeel)
    }

    @Test
    fun fiberBoundarySevenHundredNotExposed() {
        val profile = readyProfile(roughness = 700, thickness = 20)
        assertFalse(profile.fiberExposed)
        assertEquals(80, profile.fuzzThreads)
        assertEquals(300, profile.handfeel)
    }

    @Test
    fun degradedAboveNineHundred() {
        val state = host.evaluate(roughness = 950, thickness = 20, nowMs = 1L)
        assertTrue(state is RoughState.Degraded)
        assertEquals("roughness>900", (state as RoughState.Degraded).reason)
    }

    @Test
    fun emptyWhenRoughnessZero() {
        val state = host.evaluate(roughness = 0, thickness = 20, nowMs = 1L)
        assertTrue(state is RoughState.Empty)
    }

    @Test
    fun failedWhenRoughnessNegative() {
        val state = host.evaluate(roughness = -1, thickness = 20, nowMs = 1L)
        assertTrue(state is RoughState.Failed)
    }

    @Test
    fun failedWhenRoughnessAboveThousand() {
        val state = host.evaluate(roughness = 1001, thickness = 20, nowMs = 1L)
        assertTrue(state is RoughState.Failed)
    }

    @Test
    fun failedWhenThicknessZero() {
        val state = host.evaluate(roughness = 300, thickness = 0, nowMs = 1L)
        assertTrue(state is RoughState.Failed)
        assertEquals("thickness<=0", (state as RoughState.Failed).reason)
    }

    @Test
    fun failedWhenThicknessNegative() {
        val state = host.evaluate(roughness = 300, thickness = -4, nowMs = 1L)
        assertTrue(state is RoughState.Failed)
    }

    @Test
    fun maxRoughnessHandfeelFloorZero() {
        // 粗糙度 1000 > degradedThreshold 900，落 Degraded（RoughHost:37）；profile 仍带出
        val state = host.evaluate(roughness = 1000, thickness = 20, nowMs = 1700000000000L)
        assertTrue(state is RoughState.Degraded)
        val profile = (state as RoughState.Degraded).profile
        assertEquals(0, profile.handfeel)
        assertEquals(110, profile.fuzzThreads)
        assertTrue(profile.fiberExposed)
    }

    @Test
    fun degradedWhenThicknessTooLarge() {
        val state = host.evaluate(roughness = 300, thickness = 210, nowMs = 1L)
        assertTrue(state is RoughState.Degraded)
        assertEquals("thickness>200", (state as RoughState.Degraded).reason)
    }

    @Test
    fun nowMsPassedThrough() {
        val profile = readyProfile(roughness = 300, thickness = 20, nowMs = 1735000000000L)
        assertEquals(1735000000000L, profile.atMs)
    }

    @Test
    fun statsRecordStateCounts() {
        val stats = RoughStats()
        stats.record(host.evaluate(300, 20, 1L))
        stats.record(host.evaluate(950, 20, 1L))
        stats.record(host.evaluate(0, 20, 1L))
        stats.record(host.evaluate(-1, 20, 1L))
        assertEquals(1, stats.readyCount())
        assertEquals(1, stats.degradedCount())
        assertEquals(1, stats.emptyCount())
        assertEquals(1, stats.failedCount())
    }

    @Test
    fun statsExposedCountsFiberProfiles() {
        val stats = RoughStats()
        stats.record(host.evaluate(300, 20, 1L))
        stats.record(host.evaluate(701, 20, 1L))
        assertEquals(1, stats.exposedCount())
    }

    @Test
    fun statsAverageHandfeelAndThreads() {
        val stats = RoughStats()
        stats.record(host.evaluate(300, 20, 1L))
        stats.record(host.evaluate(701, 20, 1L))
        assertEquals(2, stats.profiledCount())
        assertEquals(499, stats.averageHandfeel())
        assertEquals(60, stats.averageThreads())
    }

    @Test
    fun statsFreshAveragesZeroWithoutDivisionByZero() {
        val stats = RoughStats()
        assertEquals(0, stats.averageHandfeel())
        assertEquals(0, stats.averageThreads())
        assertEquals(0, stats.threadTotal())
        assertEquals(0, stats.handfeelTotal())
    }

    @Test
    fun thresholdsAreSevenHundredAndNineHundred() {
        assertEquals(700, host.exposedThreshold())
        assertEquals(900, host.degradedThreshold())
    }

    @Test
    fun snapshotCarriesAllCounters() {
        val stats = RoughStats()
        stats.record(host.evaluate(300, 20, 1L))
        val snapshot = stats.snapshot()
        assertEquals(1, snapshot.ready)
        assertEquals(40, snapshot.threadTotal)
        assertEquals(700, snapshot.handfeelTotal)
        assertEquals(700, snapshot.averageHandfeel)
        assertEquals(40, snapshot.averageThreads)
    }

    // 对账 · 粗糙度恰 900、纸厚恰 200 都不触发降级，仍落常态。
    @Test
    fun `boundaryNineHundredAndTwoHundred stay ready`() {
        assertTrue(host.evaluate(900, 20, 1L) is RoughState.Ready)
        assertTrue(host.evaluate(300, 200, 1L) is RoughState.Ready)
    }

    // 对账 · 降级件仍计入轮廓条数并累计起毛条数，露纤维标记同样进露纤维计数。
    @Test
    fun `degraded profile counts toward profiled and exposed`() {
        val stats = RoughStats()
        val state = host.evaluate(950, 20, 1L)
        assertTrue(state is RoughState.Degraded)
        stats.record(state)
        assertEquals(1, stats.profiledCount())
        assertEquals(105, stats.threadTotal())
        assertEquals(1, stats.exposedCount())
    }
}
