package io.legado.app.core.host.cornerfold

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折角适配契约：可见宽、盖字判定、建议折角与空态文案键，逐项断言。
 */
class CornerfoldHostTest {

    private val host = CornerfoldHost()
    private val stamp = 1733548800000L

    @Test
    fun negativeFoldSideFailsWithCheckInput() {
        val r = host.diagnose(CornerfoldInput(-1, 120, stamp))
        assertTrue(r is CornerfoldResult.Failed)
        val f = r as CornerfoldResult.Failed
        assertEquals(1, f.code)
        assertEquals("corner.fold.negative", f.reasonKey)
        assertEquals("corner.fold.sug_check_input", f.suggestionKey)
    }

    @Test
    fun negativePageWidthFailsWithCheckInput() {
        val r = host.diagnose(CornerfoldInput(20, -3, stamp))
        assertTrue(r is CornerfoldResult.Failed)
        assertEquals(1, (r as CornerfoldResult.Failed).code)
    }

    @Test
    fun zeroWidthIsEmptyWithAddWidthSuggestion() {
        val r = host.diagnose(CornerfoldInput(20, 0, stamp))
        assertTrue(r is CornerfoldResult.Empty)
        val e = r as CornerfoldResult.Empty
        assertEquals("corner.fold.width_zero", e.reasonKey)
        assertEquals("corner.fold.sug_add_width", e.suggestionKey)
    }

    @Test
    fun zeroFoldSideIsEmptyWithCheckFoldSuggestion() {
        val r = host.diagnose(CornerfoldInput(0, 120, stamp))
        assertTrue(r is CornerfoldResult.Empty)
        val e = r as CornerfoldResult.Empty
        assertEquals("corner.fold.fold_zero", e.reasonKey)
        assertEquals("corner.fold.sug_check_fold", e.suggestionKey)
    }

    @Test
    fun readyComputesVisibleWidthAndSuggestedFold() {
        val r = host.diagnose(CornerfoldInput(20, 120, stamp))
        assertTrue(r is CornerfoldResult.Ready)
        val ready = r as CornerfoldResult.Ready
        assertEquals(100, ready.visibleWidth)
        assertFalse(ready.coversText)
        assertEquals(20, ready.suggestedFold)
    }

    @Test
    fun foldExactlyOneSixthOfWidthStaysReady() {
        val r = host.diagnose(CornerfoldInput(20, 120, stamp))
        assertTrue(r is CornerfoldResult.Ready)
    }

    @Test
    fun foldJustOverSixthDegradesWithSmallerSuggestion() {
        val r = host.diagnose(CornerfoldInput(21, 120, stamp))
        assertTrue(r is CornerfoldResult.Degraded)
        val d = r as CornerfoldResult.Degraded
        assertEquals(99, d.visibleWidth)
        assertEquals(20, d.suggestedFold)
        assertEquals("corner.fold.covers_text", d.reasonKey)
        assertEquals("corner.fold.sug_smaller", d.suggestionKey)
    }

    @Test
    fun foldWiderThanWidthClampsVisibleWidthToZero() {
        val r = host.diagnose(CornerfoldInput(150, 120, stamp))
        assertTrue(r is CornerfoldResult.Degraded)
        assertEquals(0, (r as CornerfoldResult.Degraded).visibleWidth)
    }

    @Test
    fun suggestedFoldIsWidthDividedBySix() {
        val r = host.diagnose(CornerfoldInput(20, 150, stamp))
        assertTrue(r is CornerfoldResult.Ready)
        val ready = r as CornerfoldResult.Ready
        assertEquals(130, ready.visibleWidth)
        assertEquals(25, ready.suggestedFold)
    }

    @Test
    fun ReadyCarriesOkCopyKeys() {
        val r = host.diagnose(CornerfoldInput(20, 120, stamp))
        val ready = r as CornerfoldResult.Ready
        assertEquals("corner.fold.ok_title", ready.titleKey)
        assertEquals("corner.fold.ok_body", ready.bodyKey)
    }

    @Test
    fun nowMsEchoedBackThroughDiagnosis() {
        val r = host.diagnose(CornerfoldInput(20, 120, stamp))
        assertEquals(stamp, host.snapshotMs(r))
        assertEquals(stamp, (r as CornerfoldResult.Ready).nowMs)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val empty = host.diagnose(CornerfoldInput(20, 0, stamp))
        val failed = host.diagnose(CornerfoldInput(-1, 120, stamp))
        val ready = host.diagnose(CornerfoldInput(20, 120, stamp))
        assertEquals("corner.fold.width_zero", host.reasonOf(empty))
        assertEquals("corner.fold.negative", host.reasonOf(failed))
        assertEquals("corner.fold.ok_title", host.reasonOf(ready))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val empty = host.diagnose(CornerfoldInput(0, 120, stamp))
        val degraded = host.diagnose(CornerfoldInput(21, 120, stamp))
        val ready = host.diagnose(CornerfoldInput(20, 120, stamp))
        assertEquals("corner.fold.sug_check_fold", host.suggestionOf(empty))
        assertEquals("corner.fold.sug_smaller", host.suggestionOf(degraded))
        assertEquals("corner.fold.sug_none", host.suggestionOf(ready))
    }

    @Test
    fun readyHasNoActionButOtherStatesDo() {
        val ready = host.diagnose(CornerfoldInput(20, 120, stamp))
        val degraded = host.diagnose(CornerfoldInput(21, 120, stamp))
        val empty = host.diagnose(CornerfoldInput(20, 0, stamp))
        val failed = host.diagnose(CornerfoldInput(-1, 120, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(degraded))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
    }

    @Test
    fun snapshotMsWorksForEveryState() {
        val empty = host.diagnose(CornerfoldInput(20, 0, stamp))
        val failed = host.diagnose(CornerfoldInput(-1, 120, stamp))
        val degraded = host.diagnose(CornerfoldInput(21, 120, stamp))
        assertEquals(stamp, host.snapshotMs(empty))
        assertEquals(stamp, host.snapshotMs(failed))
        assertEquals(stamp, host.snapshotMs(degraded))
    }

    @Test
    fun statsCountEachStateOnce() {
        val ready = CornerfoldStats.of(host.diagnose(CornerfoldInput(20, 120, stamp)))
        val empty = CornerfoldStats.of(host.diagnose(CornerfoldInput(20, 0, stamp)))
        val failed = CornerfoldStats.of(host.diagnose(CornerfoldInput(-1, 120, stamp)))
        val degraded = CornerfoldStats.of(host.diagnose(CornerfoldInput(21, 120, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        assertEquals(1, degraded.degradedCount)
    }

    @Test
    fun statsMergeSumsAllCounters() {
        val a = CornerfoldStats(readyCount = 2, emptyCount = 1)
        val b = CornerfoldStats(degradedCount = 1, failedCount = 1)
        val m = CornerfoldStats.merge(a, b)
        assertEquals(5, m.total)
        assertEquals(2, m.readyCount)
        assertEquals(1, m.degradedCount)
        assertEquals(1, m.emptyCount)
        assertEquals(1, m.failedCount)
    }

    @Test
    fun stateOfNamesEveryState() {
        val ready = host.diagnose(CornerfoldInput(20, 120, stamp))
        val degraded = host.diagnose(CornerfoldInput(21, 120, stamp))
        val empty = host.diagnose(CornerfoldInput(20, 0, stamp))
        val failed = host.diagnose(CornerfoldInput(-1, 120, stamp))
        assertEquals(CornerfoldStats.STATE_READY, CornerfoldStats.stateOf(ready))
        assertEquals(CornerfoldStats.STATE_DEGRADED, CornerfoldStats.stateOf(degraded))
        assertEquals(CornerfoldStats.STATE_EMPTY, CornerfoldStats.stateOf(empty))
        assertEquals(CornerfoldStats.STATE_FAILED, CornerfoldStats.stateOf(failed))
    }
}
