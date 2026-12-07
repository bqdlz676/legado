package io.legado.app.core.host.pagesound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PagesoundHost 音量、时长与跳音跳过契约，全部断言具体数值。
 */
class PagesoundHostTest {

    private val host = PagesoundHost()

    @Test
    fun midSpeedPlaysWithVolumeAndDuration() {
        val r = host.render(speed = 300, muted = false, sourcePresent = true, nowMs = 2000L) as SoundResult.Ready
        assertEquals(30, r.volume)
        assertEquals(120, r.durationMs)
        assertFalse(r.skip)
        assertFalse(r.muted)
    }

    @Test
    fun zeroSpeedGivesBaseDuration() {
        val r = host.render(speed = 0, muted = false, sourcePresent = true, nowMs = 2001L) as SoundResult.Ready
        assertEquals(0, r.volume)
        assertEquals(60, r.durationMs)
        assertFalse(r.skip)
    }

    @Test
    fun topSpeedSkipsAsJumpTone() {
        val r = host.render(speed = 1000, muted = false, sourcePresent = true, nowMs = 2002L) as SoundResult.Ready
        assertTrue(r.skip)
        assertEquals(0, r.volume)
        assertEquals(0, r.durationMs)
    }

    @Test
    fun justBelowSkipThresholdPlays() {
        val r = host.render(speed = 949, muted = false, sourcePresent = true, nowMs = 2003L) as SoundResult.Ready
        assertFalse(r.skip)
        assertEquals(94, r.volume)
        assertEquals(249, r.durationMs)
    }

    @Test
    fun skipThresholdBoundarySkips() {
        val r = host.render(speed = 950, muted = false, sourcePresent = true, nowMs = 2004L) as SoundResult.Ready
        assertTrue(r.skip)
        assertEquals(0, r.volume)
    }

    @Test
    fun mutedRequestZeroesVolumeAndDuration() {
        val r = host.render(speed = 300, muted = true, sourcePresent = true, nowMs = 2005L) as SoundResult.Ready
        assertEquals(0, r.volume)
        assertEquals(0, r.durationMs)
        assertFalse(r.skip)
        assertTrue(r.muted)
    }

    @Test
    fun missingSourceIsEmpty() {
        val r = host.render(speed = 300, muted = false, sourcePresent = false, nowMs = 2006L)
        assertTrue(r is SoundResult.Empty)
        assertEquals("sound.source.missing", (r as SoundResult.Empty).reasonKey)
    }

    @Test
    fun negativeSpeedIsFailed() {
        val r = host.render(speed = -1, muted = false, sourcePresent = true, nowMs = 2007L)
        assertTrue(r is SoundResult.Failed)
        val f = r as SoundResult.Failed
        assertEquals(1, f.code)
        assertEquals("sound.speed.negative", f.reasonKey)
    }

    @Test
    fun overmaxSpeedIsClampedDegraded() {
        val r = host.render(speed = 1200, muted = false, sourcePresent = true, nowMs = 2008L) as SoundResult.Degraded
        assertEquals(1200, r.rawSpeed)
        assertEquals(1000, r.speed)
        assertEquals(200, r.clampedBy)
        assertTrue(r.skip)
    }

    @Test
    fun highButPlayableSpeedVolumeAndDuration() {
        val r = host.render(speed = 900, muted = false, sourcePresent = true, nowMs = 2009L) as SoundResult.Ready
        assertEquals(90, r.volume)
        assertEquals(240, r.durationMs)
        assertFalse(r.skip)
    }

    @Test
    fun halfSpeedVolumeAndDuration() {
        val r = host.render(speed = 500, muted = false, sourcePresent = true, nowMs = 2010L) as SoundResult.Ready
        assertEquals(50, r.volume)
        assertEquals(160, r.durationMs)
    }

    @Test
    fun mutedWithSourceIsReady() {
        val r = host.render(speed = 700, muted = true, sourcePresent = true, nowMs = 2011L)
        assertTrue(r is SoundResult.Ready)
        assertEquals(0, (r as SoundResult.Ready).volume)
    }

    @Test
    fun statsCountersAccumulateByStage() {
        host.render(speed = 100, muted = false, sourcePresent = true, nowMs = 2012L)
        host.render(speed = 2000, muted = false, sourcePresent = true, nowMs = 2013L)
        host.render(speed = 100, muted = false, sourcePresent = false, nowMs = 2014L)
        host.render(speed = -5, muted = false, sourcePresent = true, nowMs = 2015L)
        assertEquals(4, host.stats.eventTotal)
        assertEquals(1, host.stats.readyCount)
        assertEquals(1, host.stats.degradedCount)
        assertEquals(1, host.stats.emptyCount)
        assertEquals(1, host.stats.failedCount)
    }

    @Test
    fun mutedAndSkippedCountersTrack() {
        host.render(speed = 100, muted = true, sourcePresent = true, nowMs = 2016L)
        host.render(speed = 1000, muted = false, sourcePresent = true, nowMs = 2017L)
        assertEquals(1, host.stats.mutedCount)
        assertEquals(1, host.stats.skippedCount)
    }

    @Test
    fun averagesDivideOnlyAfterSamples() {
        assertEquals(0, host.stats.avgVolume())
        assertEquals(0, host.stats.avgDurationMs())
        host.render(speed = 200, muted = false, sourcePresent = true, nowMs = 2018L)
        assertEquals(20, host.stats.avgVolume())
        assertEquals(100, host.stats.avgDurationMs())
    }

    @Test
    fun lastMsRecordsIncomingClock() {
        host.render(speed = 10, muted = false, sourcePresent = true, nowMs = 8888L)
        assertEquals(8888L, host.stats.lastMs)
    }
}
