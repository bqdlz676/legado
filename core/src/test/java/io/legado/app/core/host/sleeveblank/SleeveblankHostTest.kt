package io.legado.app.core.host.sleeveblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态诊断契约：开口为零、套长非法、书高为零三态的文案键与建议逐项断言。
 */
class SleeveblankHostTest {

    private val host = SleeveblankHost()
    private val stamp = 1733548800000L

    @Test
    fun negativeSleeveLengthFailsWithIllegalCode() {
        val r = host.diagnose(SleeveblankInput(20, -2, 200, stamp))
        assertTrue(r is SleeveblankResult.Failed)
        val f = r as SleeveblankResult.Failed
        assertEquals(1, f.code)
        assertEquals("sleeve.blank.length_illegal", f.reasonKey)
        assertEquals("sleeve.blank.sug_pick_length", f.suggestionKey)
    }

    @Test
    fun zeroOpeningIsEmptyWithAddOpeningSuggestion() {
        val r = host.diagnose(SleeveblankInput(0, 200, 200, stamp))
        assertTrue(r is SleeveblankResult.Empty)
        val e = r as SleeveblankResult.Empty
        assertEquals("sleeve.blank.opening_zero", e.reasonKey)
        assertEquals("sleeve.blank.sug_add_opening", e.suggestionKey)
    }

    @Test
    fun zeroHeightIsEmptyWithAddBookSuggestion() {
        val r = host.diagnose(SleeveblankInput(20, 200, 0, stamp))
        assertTrue(r is SleeveblankResult.Empty)
        val e = r as SleeveblankResult.Empty
        assertEquals("sleeve.blank.height_zero", e.reasonKey)
        assertEquals("sleeve.blank.sug_add_book", e.suggestionKey)
    }

    @Test
    fun negativeOpeningFailsWithNegativeCode() {
        val r = host.diagnose(SleeveblankInput(-1, 200, 200, stamp))
        assertTrue(r is SleeveblankResult.Failed)
        assertEquals(2, (r as SleeveblankResult.Failed).code)
        assertEquals("sleeve.blank.dimension_negative", r.reasonKey)
    }

    @Test
    fun negativeHeightFailsWithCheckSuggestion() {
        val r = host.diagnose(SleeveblankInput(20, 200, -3, stamp))
        assertTrue(r is SleeveblankResult.Failed)
        assertEquals(2, (r as SleeveblankResult.Failed).code)
        assertEquals("sleeve.blank.sug_check_input", r.suggestionKey)
    }

    @Test
    fun zeroSleeveLengthDegradesWithAddLengthSuggestion() {
        val r = host.diagnose(SleeveblankInput(20, 0, 200, stamp))
        assertTrue(r is SleeveblankResult.Degraded)
        val d = r as SleeveblankResult.Degraded
        assertEquals("sleeve.blank.length_zero", d.reasonKey)
        assertEquals("sleeve.blank.sug_add_length", d.suggestionKey)
    }

    @Test
    fun allValidDimensionsAssembleReadyCopy() {
        val r = host.diagnose(SleeveblankInput(20, 200, 200, stamp))
        assertTrue(r is SleeveblankResult.Ready)
        val ready = r as SleeveblankResult.Ready
        assertEquals("sleeve.blank.ok_title", ready.titleKey)
        assertEquals("sleeve.blank.ok_body", ready.bodyKey)
        assertEquals("sleeve.blank.sug_none", ready.suggestionKey)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val emptyOpening = host.diagnose(SleeveblankInput(0, 200, 200, stamp))
        val failed = host.diagnose(SleeveblankInput(20, -2, 200, stamp))
        val degraded = host.diagnose(SleeveblankInput(20, 0, 200, stamp))
        val ready = host.diagnose(SleeveblankInput(20, 200, 200, stamp))
        assertEquals("sleeve.blank.opening_zero", host.reasonOf(emptyOpening))
        assertEquals("sleeve.blank.length_illegal", host.reasonOf(failed))
        assertEquals("sleeve.blank.length_zero", host.reasonOf(degraded))
        assertEquals("sleeve.blank.ok_title", host.reasonOf(ready))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val emptyHeight = host.diagnose(SleeveblankInput(20, 200, 0, stamp))
        val degraded = host.diagnose(SleeveblankInput(20, 0, 200, stamp))
        assertEquals("sleeve.blank.sug_add_book", host.suggestionOf(emptyHeight))
        assertEquals("sleeve.blank.sug_add_length", host.suggestionOf(degraded))
    }

    @Test
    fun readyHasNoActionButEveryOtherStateDoes() {
        val ready = host.diagnose(SleeveblankInput(20, 200, 200, stamp))
        val degraded = host.diagnose(SleeveblankInput(20, 0, 200, stamp))
        val empty = host.diagnose(SleeveblankInput(0, 200, 200, stamp))
        val failed = host.diagnose(SleeveblankInput(20, -2, 200, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(degraded))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
    }

    @Test
    fun snapshotMsWorksForEveryState() {
        val ready = host.diagnose(SleeveblankInput(20, 200, 200, stamp))
        val degraded = host.diagnose(SleeveblankInput(20, 0, 200, stamp))
        val empty = host.diagnose(SleeveblankInput(0, 200, 200, stamp))
        val failed = host.diagnose(SleeveblankInput(20, -2, 200, stamp))
        assertEquals(stamp, host.snapshotMs(ready))
        assertEquals(stamp, host.snapshotMs(degraded))
        assertEquals(stamp, host.snapshotMs(empty))
        assertEquals(stamp, host.snapshotMs(failed))
    }

    @Test
    fun statsOfCountsEachStateOnce() {
        val ready = SleeveblankStats.of(host.diagnose(SleeveblankInput(20, 200, 200, stamp)))
        val empty = SleeveblankStats.of(host.diagnose(SleeveblankInput(0, 200, 200, stamp)))
        val failed = SleeveblankStats.of(host.diagnose(SleeveblankInput(20, -2, 200, stamp)))
        val degraded = SleeveblankStats.of(host.diagnose(SleeveblankInput(20, 0, 200, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        assertEquals(1, degraded.degradedCount)
    }

    @Test
    fun statsMergeSumsAllCounters() {
        val a = SleeveblankStats(readyCount = 2, emptyCount = 1)
        val b = SleeveblankStats(degradedCount = 1, failedCount = 1)
        val m = SleeveblankStats.merge(a, b)
        assertEquals(5, m.total)
        assertEquals(2, m.readyCount)
        assertEquals(1, m.degradedCount)
        assertEquals(1, m.emptyCount)
        assertEquals(1, m.failedCount)
    }

    @Test
    fun nowMsEchoedBackThroughFailedDiagnosis() {
        val r = host.diagnose(SleeveblankInput(20, -2, 200, stamp))
        assertEquals(stamp, host.snapshotMs(r))
        assertEquals(stamp, (r as SleeveblankResult.Failed).nowMs)
    }

    @Test
    fun openingZeroCarriesExactEmptyCopy() {
        val e = host.diagnose(SleeveblankInput(0, 200, 200, stamp)) as SleeveblankResult.Empty
        assertEquals("sleeve.blank.opening_zero", e.reasonKey)
        assertEquals("sleeve.blank.sug_add_opening", e.suggestionKey)
    }

    @Test
    fun heightZeroCarriesExactEmptyCopy() {
        val e = host.diagnose(SleeveblankInput(20, 200, 0, stamp)) as SleeveblankResult.Empty
        assertEquals("sleeve.blank.height_zero", e.reasonKey)
        assertEquals("sleeve.blank.sug_add_book", e.suggestionKey)
    }

    @Test
    fun illegalLengthCarriesExactFailureCode() {
        val f = host.diagnose(SleeveblankInput(20, -2, 200, stamp)) as SleeveblankResult.Failed
        assertEquals(1, f.code)
        assertEquals("sleeve.blank.length_illegal", f.reasonKey)
    }
}
