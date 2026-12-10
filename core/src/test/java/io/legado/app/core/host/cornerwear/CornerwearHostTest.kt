package io.legado.app.core.host.cornerwear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 磨损诊断契约：磨损度收口、破角阈值、分级建议与空态文案键，逐项断言。
 */
class CornerwearHostTest {

    private val host = CornerwearHost()
    private val stamp = 1733548800000L

    @Test
    fun negativeTurnCountFailsWithCheckInput() {
        val r = host.diagnose(CornerwearInput(-1, 3, stamp))
        assertTrue(r is CornerwearResult.Failed)
        val f = r as CornerwearResult.Failed
        assertEquals(1, f.code)
        assertEquals("corner.wear.negative", f.reasonKey)
    }

    @Test
    fun gradeZeroFailsWithCheckGrade() {
        val r = host.diagnose(CornerwearInput(10, 0, stamp))
        assertTrue(r is CornerwearResult.Failed)
        val f = r as CornerwearResult.Failed
        assertEquals(2, f.code)
        assertEquals("corner.wear.grade_illegal", f.reasonKey)
        assertEquals("corner.wear.sug_check_grade", f.suggestionKey)
    }

    @Test
    fun gradeSixFailsAsIllegal() {
        val r = host.diagnose(CornerwearInput(10, 6, stamp))
        assertTrue(r is CornerwearResult.Failed)
        assertEquals(2, (r as CornerwearResult.Failed).code)
    }

    @Test
    fun zeroTurnIsEmptyWithKeepRecordSuggestion() {
        val r = host.diagnose(CornerwearInput(0, 3, stamp))
        assertTrue(r is CornerwearResult.Empty)
        val e = r as CornerwearResult.Empty
        assertEquals("corner.wear.no_turn", e.reasonKey)
        assertEquals("corner.wear.sug_keep_record", e.suggestionKey)
    }

    @Test
    fun lightWearStaysReadyWithNoReplaceHint() {
        val r = host.diagnose(CornerwearInput(50, 3, stamp))
        assertTrue(r is CornerwearResult.Ready)
        val ready = r as CornerwearResult.Ready
        assertEquals(300, ready.wear)
        assertFalse(ready.broken)
        assertFalse(ready.suggestReplace)
    }

    @Test
    fun wearExactlyFiveHundredStaysReady() {
        val r = host.diagnose(CornerwearInput(250, 5, stamp))
        assertTrue(r is CornerwearResult.Ready)
        assertEquals(500, (r as CornerwearResult.Ready).wear)
    }

    @Test
    fun wearJustOverFiveHundredDegradesWornWithReinforce() {
        val r = host.diagnose(CornerwearInput(84, 3, stamp))
        assertTrue(r is CornerwearResult.Degraded)
        val d = r as CornerwearResult.Degraded
        assertEquals(504, d.wear)
        assertFalse(d.broken)
        assertEquals("corner.wear.worn", d.reasonKey)
        assertEquals("corner.wear.sug_reinforce", d.suggestionKey)
    }

    @Test
    fun wearOverEightHundredMarksBrokenAndReplacesGuard() {
        val r = host.diagnose(CornerwearInput(81, 1, stamp))
        assertTrue(r is CornerwearResult.Degraded)
        val d = r as CornerwearResult.Degraded
        assertEquals(810, d.wear)
        assertTrue(d.broken)
        assertEquals("corner.wear.broken", d.reasonKey)
        assertEquals("corner.wear.sug_replace_guard", d.suggestionKey)
    }

    @Test
    fun wearExactlyEightHundredIsNotBroken() {
        val r = host.diagnose(CornerwearInput(80, 1, stamp))
        assertTrue(r is CornerwearResult.Degraded)
        val d = r as CornerwearResult.Degraded
        assertEquals(800, d.wear)
        assertFalse(d.broken)
        assertEquals("corner.wear.worn", d.reasonKey)
    }

    @Test
    fun wearClampsAtThousandForHugeTurnCount() {
        val r = host.diagnose(CornerwearInput(200, 1, stamp))
        assertTrue(r is CornerwearResult.Degraded)
        val d = r as CornerwearResult.Degraded
        assertEquals(1000, d.wear)
        assertTrue(d.broken)
    }

    @Test
    fun tougherPaperWearsSlowerThanRoughPaper() {
        val tough = host.diagnose(CornerwearInput(100, 5, stamp))
        val rough = host.diagnose(CornerwearInput(100, 1, stamp))
        assertEquals(200, (tough as CornerwearResult.Ready).wear)
        assertTrue(rough is CornerwearResult.Degraded)
        assertEquals(1000, (rough as CornerwearResult.Degraded).wear)
    }

    @Test
    fun ReadyCarriesOkCopyKeys() {
        val r = host.diagnose(CornerwearInput(50, 3, stamp))
        val ready = r as CornerwearResult.Ready
        assertEquals("corner.wear.ok_title", ready.titleKey)
        assertEquals("corner.wear.ok_body", ready.bodyKey)
    }

    @Test
    fun nowMsEchoedBackThroughDiagnosis() {
        val r = host.diagnose(CornerwearInput(50, 3, stamp))
        assertEquals(stamp, host.snapshotMs(r))
        assertEquals(stamp, (r as CornerwearResult.Ready).nowMs)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val empty = host.diagnose(CornerwearInput(0, 3, stamp))
        val failed = host.diagnose(CornerwearInput(-1, 3, stamp))
        val ready = host.diagnose(CornerwearInput(50, 3, stamp))
        assertEquals("corner.wear.no_turn", host.reasonOf(empty))
        assertEquals("corner.wear.negative", host.reasonOf(failed))
        assertEquals("corner.wear.ok_title", host.reasonOf(ready))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val empty = host.diagnose(CornerwearInput(0, 3, stamp))
        val broken = host.diagnose(CornerwearInput(81, 1, stamp))
        val ready = host.diagnose(CornerwearInput(50, 3, stamp))
        assertEquals("corner.wear.sug_keep_record", host.suggestionOf(empty))
        assertEquals("corner.wear.sug_replace_guard", host.suggestionOf(broken))
        assertEquals("corner.wear.sug_none", host.suggestionOf(ready))
    }

    @Test
    fun readyHasNoActionButOtherStatesDo() {
        val ready = host.diagnose(CornerwearInput(50, 3, stamp))
        val degraded = host.diagnose(CornerwearInput(84, 3, stamp))
        val empty = host.diagnose(CornerwearInput(0, 3, stamp))
        val failed = host.diagnose(CornerwearInput(-1, 3, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(degraded))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
    }

    @Test
    fun snapshotMsWorksForEveryState() {
        val empty = host.diagnose(CornerwearInput(0, 3, stamp))
        val failed = host.diagnose(CornerwearInput(-1, 3, stamp))
        val degraded = host.diagnose(CornerwearInput(84, 3, stamp))
        assertEquals(stamp, host.snapshotMs(empty))
        assertEquals(stamp, host.snapshotMs(failed))
        assertEquals(stamp, host.snapshotMs(degraded))
    }

    @Test
    fun statsCountEachStateOnce() {
        val ready = CornerwearStats.of(host.diagnose(CornerwearInput(50, 3, stamp)))
        val empty = CornerwearStats.of(host.diagnose(CornerwearInput(0, 3, stamp)))
        val failed = CornerwearStats.of(host.diagnose(CornerwearInput(-1, 3, stamp)))
        val degraded = CornerwearStats.of(host.diagnose(CornerwearInput(84, 3, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        assertEquals(1, degraded.degradedCount)
    }

    @Test
    fun statsMergeSumsAllCounters() {
        val a = CornerwearStats(readyCount = 2, emptyCount = 1)
        val b = CornerwearStats(degradedCount = 1, failedCount = 1)
        val m = CornerwearStats.merge(a, b)
        assertEquals(5, m.total)
        assertEquals(2, m.readyCount)
        assertEquals(1, m.degradedCount)
        assertEquals(1, m.emptyCount)
        assertEquals(1, m.failedCount)
    }

    @Test
    fun stateOfNamesEveryState() {
        val ready = host.diagnose(CornerwearInput(50, 3, stamp))
        val degraded = host.diagnose(CornerwearInput(84, 3, stamp))
        val empty = host.diagnose(CornerwearInput(0, 3, stamp))
        val failed = host.diagnose(CornerwearInput(-1, 3, stamp))
        assertEquals(CornerwearStats.STATE_READY, CornerwearStats.stateOf(ready))
        assertEquals(CornerwearStats.STATE_DEGRADED, CornerwearStats.stateOf(degraded))
        assertEquals(CornerwearStats.STATE_EMPTY, CornerwearStats.stateOf(empty))
        assertEquals(CornerwearStats.STATE_FAILED, CornerwearStats.stateOf(failed))
    }
}
