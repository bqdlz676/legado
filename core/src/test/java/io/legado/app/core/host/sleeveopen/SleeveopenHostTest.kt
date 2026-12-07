package io.legado.app.core.host.sleeveopen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 开口匹配契约：余量、束带判定与建议宽逐项断言，覆盖正例、边界与非法输入。
 */
class SleeveopenHostTest {

    private val host = SleeveopenHost()
    private val stamp = 1733548800000L

    @Test
    fun negativeOpeningFails() {
        val r = host.diagnose(SleeveopenInput(-1, 20, stamp))
        assertTrue(r is SleeveopenResult.Failed)
        assertEquals(1, (r as SleeveopenResult.Failed).code)
        assertEquals("sleeve.open.negative", r.reasonKey)
    }

    @Test
    fun negativeThicknessFailsWithCheckSuggestion() {
        val r = host.diagnose(SleeveopenInput(20, -2, stamp))
        assertTrue(r is SleeveopenResult.Failed)
        assertEquals(1, (r as SleeveopenResult.Failed).code)
        assertEquals("sleeve.open.sug_check_input", r.suggestionKey)
    }

    @Test
    fun zeroThicknessIsEmptyWithAddBookSuggestion() {
        val r = host.diagnose(SleeveopenInput(20, 0, stamp))
        assertTrue(r is SleeveopenResult.Empty)
        val e = r as SleeveopenResult.Empty
        assertEquals("sleeve.open.thick_zero", e.reasonKey)
        assertEquals("sleeve.open.sug_add_book", e.suggestionKey)
    }

    @Test
    fun narrowSleeveDegradesWithNegativeMargin() {
        val r = host.diagnose(SleeveopenInput(20, 32, stamp))
        assertTrue(r is SleeveopenResult.Degraded)
        val d = r as SleeveopenResult.Degraded
        assertEquals(-12, d.margin)
        assertEquals(40, d.suggestedWidth)
        assertEquals("sleeve.open.narrow", d.reasonKey)
        assertEquals("sleeve.open.sug_pick_larger", d.suggestionKey)
    }

    @Test
    fun comfortableFitReadyWithoutBand() {
        val r = host.diagnose(SleeveopenInput(40, 32, stamp))
        assertTrue(r is SleeveopenResult.Ready)
        val ready = r as SleeveopenResult.Ready
        assertEquals(8, ready.margin)
        assertFalse(ready.needsBand)
        assertEquals(40, ready.suggestedWidth)
        assertEquals("sleeve.open.sug_none", ready.suggestionKey)
    }

    @Test
    fun looseFitNeedsBand() {
        val r = host.diagnose(SleeveopenInput(48, 32, stamp))
        assertTrue(r is SleeveopenResult.Ready)
        val ready = r as SleeveopenResult.Ready
        assertEquals(16, ready.margin)
        assertTrue(ready.needsBand)
        assertEquals("sleeve.open.sug_add_band", ready.suggestionKey)
    }

    @Test
    fun suggestedWidthIsThicknessPlusQuarter() {
        val r = host.diagnose(SleeveopenInput(40, 32, stamp)) as SleeveopenResult.Ready
        assertEquals(40, r.suggestedWidth)
    }

    @Test
    fun bandBoundaryExactQuarterDoesNotTriggerBand() {
        val r = host.diagnose(SleeveopenInput(25, 20, stamp)) as SleeveopenResult.Ready
        assertEquals(5, r.margin)
        assertFalse(r.needsBand)
    }

    @Test
    fun nowMsEchoedBackThroughDiagnosis() {
        val r = host.diagnose(SleeveopenInput(40, 32, stamp))
        assertEquals(stamp, host.snapshotMs(r))
        assertEquals(stamp, (r as SleeveopenResult.Ready).nowMs)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val empty = host.diagnose(SleeveopenInput(20, 0, stamp))
        val failed = host.diagnose(SleeveopenInput(-1, 20, stamp))
        val ready = host.diagnose(SleeveopenInput(40, 32, stamp))
        assertEquals("sleeve.open.thick_zero", host.reasonOf(empty))
        assertEquals("sleeve.open.negative", host.reasonOf(failed))
        assertEquals("sleeve.open.ok_title", host.reasonOf(ready))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val degraded = host.diagnose(SleeveopenInput(20, 32, stamp))
        val empty = host.diagnose(SleeveopenInput(20, 0, stamp))
        assertEquals("sleeve.open.sug_pick_larger", host.suggestionOf(degraded))
        assertEquals("sleeve.open.sug_add_book", host.suggestionOf(empty))
    }

    @Test
    fun hasActionFlagsBandReadyAndEveryOtherState() {
        val loose = host.diagnose(SleeveopenInput(48, 32, stamp))
        val steady = host.diagnose(SleeveopenInput(40, 32, stamp))
        val degraded = host.diagnose(SleeveopenInput(20, 32, stamp))
        val empty = host.diagnose(SleeveopenInput(20, 0, stamp))
        val failed = host.diagnose(SleeveopenInput(-1, 20, stamp))
        assertTrue(host.hasAction(loose))
        assertFalse(host.hasAction(steady))
        assertTrue(host.hasAction(degraded))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
    }

    @Test
    fun snapshotMsWorksForEveryState() {
        val empty = host.diagnose(SleeveopenInput(20, 0, stamp))
        val failed = host.diagnose(SleeveopenInput(-1, 20, stamp))
        val degraded = host.diagnose(SleeveopenInput(20, 32, stamp))
        assertEquals(stamp, host.snapshotMs(empty))
        assertEquals(stamp, host.snapshotMs(failed))
        assertEquals(stamp, host.snapshotMs(degraded))
    }

    @Test
    fun statsOfCountsEachStateOnce() {
        val ready = SleeveopenStats.of(host.diagnose(SleeveopenInput(40, 32, stamp)))
        val empty = SleeveopenStats.of(host.diagnose(SleeveopenInput(20, 0, stamp)))
        val failed = SleeveopenStats.of(host.diagnose(SleeveopenInput(-1, 20, stamp)))
        val degraded = SleeveopenStats.of(host.diagnose(SleeveopenInput(20, 32, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        assertEquals(1, degraded.degradedCount)
    }

    @Test
    fun statsMergeSumsAllCounters() {
        val a = SleeveopenStats(readyCount = 2, emptyCount = 1)
        val b = SleeveopenStats(degradedCount = 1, failedCount = 1)
        val m = SleeveopenStats.merge(a, b)
        assertEquals(5, m.total)
        assertEquals(2, m.readyCount)
        assertEquals(1, m.degradedCount)
        assertEquals(1, m.emptyCount)
        assertEquals(1, m.failedCount)
    }

    @Test
    fun smallThicknessDivisionKeepsIntegerSuggestion() {
        val r = host.diagnose(SleeveopenInput(3, 3, stamp)) as SleeveopenResult.Ready
        assertEquals(0, r.margin)
        assertFalse(r.needsBand)
        assertEquals(3, r.suggestedWidth)
    }
}
