package io.legado.app.core.host.pageblank2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pageblank2Host 三类空态与降级归类契约，全部断言具体数值与文案键。
 */
class Pageblank2HostTest {

    private val host = Pageblank2Host()

    @Test
    fun normalPageIsReady() {
        val r = host.inspect(width = 800, progress = 500, muted = false, sourcePresent = true, nowMs = 4000L)
        assertTrue(r is BlankResult.Ready)
        val ready = r as BlankResult.Ready
        assertEquals("blank.ready.idle", ready.messageKey)
        assertTrue(ready.suggestion.isNotEmpty())
    }

    @Test
    fun zeroWidthIsWidthZeroEmpty() {
        val r = host.inspect(width = 0, progress = 500, muted = false, sourcePresent = true, nowMs = 4001L)
        assertTrue(r is BlankResult.Empty)
        val empty = r as BlankResult.Empty
        assertEquals(BlankKind.WIDTH_ZERO, empty.kind)
        assertEquals("blank.width.zero", empty.messageKey)
        assertTrue(empty.suggestion.isNotEmpty())
    }

    @Test
    fun negativeProgressIsProgressRangeEmpty() {
        val r = host.inspect(width = 800, progress = -1, muted = false, sourcePresent = true, nowMs = 4002L)
        val empty = r as BlankResult.Empty
        assertEquals(BlankKind.PROGRESS_RANGE, empty.kind)
        assertEquals("blank.progress.range", empty.messageKey)
    }

    @Test
    fun overmaxProgressIsProgressRangeEmpty() {
        val r = host.inspect(width = 800, progress = 1001, muted = false, sourcePresent = true, nowMs = 4003L)
        val empty = r as BlankResult.Empty
        assertEquals(BlankKind.PROGRESS_RANGE, empty.kind)
        assertEquals("blank.progress.range", empty.messageKey)
    }

    @Test
    fun mutedWithoutSourceIsMutedNoSourceEmpty() {
        val r = host.inspect(width = 800, progress = 500, muted = true, sourcePresent = false, nowMs = 4004L)
        val empty = r as BlankResult.Empty
        assertEquals(BlankKind.MUTED_NO_SOURCE, empty.kind)
        assertEquals("blank.muted.no_source", empty.messageKey)
        assertTrue(empty.suggestion.isNotEmpty())
    }

    @Test
    fun mutedWithSourceIsReady() {
        val r = host.inspect(width = 800, progress = 500, muted = true, sourcePresent = true, nowMs = 4005L)
        assertTrue(r is BlankResult.Ready)
    }

    @Test
    fun unmutedWithoutSourceIsReady() {
        val r = host.inspect(width = 800, progress = 500, muted = false, sourcePresent = false, nowMs = 4006L)
        assertTrue(r is BlankResult.Ready)
    }

    @Test
    fun negativeWidthIsFailed() {
        val r = host.inspect(width = -3, progress = 500, muted = false, sourcePresent = true, nowMs = 4007L)
        assertTrue(r is BlankResult.Failed)
        val failed = r as BlankResult.Failed
        assertEquals(1, failed.code)
        assertEquals("blank.width.negative", failed.reasonKey)
    }

    @Test
    fun narrowPageIsDegraded() {
        val r = host.inspect(width = 20, progress = 500, muted = false, sourcePresent = true, nowMs = 4008L)
        assertTrue(r is BlankResult.Degraded)
        val degraded = r as BlankResult.Degraded
        assertEquals(BlankKind.NARROW, degraded.kind)
        assertEquals("blank.narrow", degraded.messageKey)
    }

    @Test
    fun boundaryNarrowWidthIsReady() {
        val r = host.inspect(width = 48, progress = 500, muted = false, sourcePresent = true, nowMs = 4009L)
        assertTrue(r is BlankResult.Ready)
    }

    @Test
    fun progressBoundariesAreReady() {
        val low = host.inspect(width = 800, progress = 0, muted = false, sourcePresent = true, nowMs = 4010L)
        val high = host.inspect(width = 800, progress = 1000, muted = false, sourcePresent = true, nowMs = 4011L)
        assertTrue(low is BlankResult.Ready)
        assertTrue(high is BlankResult.Ready)
    }

    @Test
    fun emptySuggestionsAreNonEmpty() {
        val zero = host.inspect(width = 0, progress = 500, muted = false, sourcePresent = true, nowMs = 4012L) as BlankResult.Empty
        val range = host.inspect(width = 800, progress = -9, muted = false, sourcePresent = true, nowMs = 4013L) as BlankResult.Empty
        val muted = host.inspect(width = 800, progress = 500, muted = true, sourcePresent = false, nowMs = 4014L) as BlankResult.Empty
        assertTrue(zero.suggestion.isNotEmpty())
        assertTrue(range.suggestion.isNotEmpty())
        assertTrue(muted.suggestion.isNotEmpty())
    }

    @Test
    fun statsCountersAccumulateByEmptyKind() {
        host.inspect(width = 0, progress = 500, muted = false, sourcePresent = true, nowMs = 4015L)
        host.inspect(width = 800, progress = 2000, muted = false, sourcePresent = true, nowMs = 4016L)
        host.inspect(width = 800, progress = 500, muted = true, sourcePresent = false, nowMs = 4017L)
        host.inspect(width = 800, progress = 500, muted = false, sourcePresent = true, nowMs = 4018L)
        assertEquals(4, host.stats.eventTotal)
        assertEquals(1, host.stats.emptyWidthZero)
        assertEquals(1, host.stats.emptyProgress)
        assertEquals(1, host.stats.emptyMutedNoSource)
        assertEquals(1, host.stats.readyCount)
        assertEquals(3, host.stats.emptyTotal())
    }

    @Test
    fun narrowDegradedCounterTracks() {
        host.inspect(width = 12, progress = 500, muted = false, sourcePresent = true, nowMs = 4019L)
        assertEquals(1, host.stats.degradedCount)
    }

    @Test
    fun widthZeroWinsOverProgressRange() {
        val r = host.inspect(width = 0, progress = 5000, muted = false, sourcePresent = true, nowMs = 4020L)
        val empty = r as BlankResult.Empty
        assertEquals(BlankKind.WIDTH_ZERO, empty.kind)
    }

    @Test
    fun negativeWidthFailedCounterTracks() {
        host.inspect(width = -1, progress = 500, muted = false, sourcePresent = true, nowMs = 4021L)
        assertEquals(1, host.stats.failedCount)
    }

    @Test
    fun lastMsRecordsIncomingClock() {
        host.inspect(width = 800, progress = 500, muted = false, sourcePresent = true, nowMs = 6666L)
        assertEquals(6666L, host.stats.lastMs)
    }
}
