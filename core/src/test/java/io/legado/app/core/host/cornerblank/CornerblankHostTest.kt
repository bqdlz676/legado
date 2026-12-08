package io.legado.app.core.host.cornerblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书角空态契约：边长为零、页厚非法、页宽为零三态文案键与建议，逐项断言。
 */
class CornerblankHostTest {

    private val host = CornerblankHost()
    private val stamp = 1733548800000L

    @Test
    fun negativeSideFailsWithCheckInput() {
        val r = host.diagnose(CornerblankInput(-1, 10, 120, stamp))
        assertTrue(r is CornerblankResult.Failed)
        val f = r as CornerblankResult.Failed
        assertEquals(1, f.code)
        assertEquals("corner.blank.negative", f.reasonKey)
        assertEquals("corner.blank.sug_check_input", f.suggestionKey)
    }

    @Test
    fun negativeThicknessFailsWithCheckInput() {
        val r = host.diagnose(CornerblankInput(20, -2, 120, stamp))
        assertTrue(r is CornerblankResult.Failed)
        assertEquals(1, (r as CornerblankResult.Failed).code)
    }

    @Test
    fun negativeWidthFailsWithCheckInput() {
        val r = host.diagnose(CornerblankInput(20, 10, -3, stamp))
        assertTrue(r is CornerblankResult.Failed)
        assertEquals(1, (r as CornerblankResult.Failed).code)
    }

    @Test
    fun zeroSideIsEmptyWithAddSideSuggestion() {
        val r = host.diagnose(CornerblankInput(0, 10, 120, stamp))
        assertTrue(r is CornerblankResult.Empty)
        val e = r as CornerblankResult.Empty
        assertEquals("corner.blank.side_zero", e.reasonKey)
        assertEquals("corner.blank.sug_add_side", e.suggestionKey)
    }

    @Test
    fun zeroThicknessIsEmptyWithCheckThickSuggestion() {
        val r = host.diagnose(CornerblankInput(20, 0, 120, stamp))
        assertTrue(r is CornerblankResult.Empty)
        val e = r as CornerblankResult.Empty
        assertEquals("corner.blank.thick_illegal", e.reasonKey)
        assertEquals("corner.blank.sug_check_thick", e.suggestionKey)
    }

    @Test
    fun zeroWidthIsEmptyWithAddWidthSuggestion() {
        val r = host.diagnose(CornerblankInput(20, 10, 0, stamp))
        assertTrue(r is CornerblankResult.Empty)
        val e = r as CornerblankResult.Empty
        assertEquals("corner.blank.width_zero", e.reasonKey)
        assertEquals("corner.blank.sug_add_width", e.suggestionKey)
    }

    @Test
    fun sideZeroTakesPrecedenceOverOtherZeros() {
        val r = host.diagnose(CornerblankInput(0, 0, 0, stamp))
        assertTrue(r is CornerblankResult.Empty)
        assertEquals("corner.blank.side_zero", (r as CornerblankResult.Empty).reasonKey)
    }

    @Test
    fun sideTooThinDegradesWithLengthenSuggestion() {
        val r = host.diagnose(CornerblankInput(15, 10, 120, stamp))
        assertTrue(r is CornerblankResult.Degraded)
        val d = r as CornerblankResult.Degraded
        assertEquals("corner.blank.too_thin", d.reasonKey)
        assertEquals("corner.blank.sug_lengthen", d.suggestionKey)
    }

    @Test
    fun sideEqualsDoubleThicknessStaysReady() {
        val r = host.diagnose(CornerblankInput(20, 10, 120, stamp))
        assertTrue(r is CornerblankResult.Ready)
    }

    @Test
    fun readyWhenAllInputsAreValid() {
        val r = host.diagnose(CornerblankInput(24, 10, 120, stamp))
        assertTrue(r is CornerblankResult.Ready)
        val ready = r as CornerblankResult.Ready
        assertEquals("corner.blank.ok_title", ready.titleKey)
        assertEquals("corner.blank.ok_body", ready.bodyKey)
    }

    @Test
    fun nowMsEchoedBackThroughDiagnosis() {
        val r = host.diagnose(CornerblankInput(20, 10, 120, stamp))
        assertEquals(stamp, host.snapshotMs(r))
        assertEquals(stamp, (r as CornerblankResult.Ready).nowMs)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val empty = host.diagnose(CornerblankInput(0, 10, 120, stamp))
        val failed = host.diagnose(CornerblankInput(-1, 10, 120, stamp))
        val ready = host.diagnose(CornerblankInput(20, 10, 120, stamp))
        assertEquals("corner.blank.side_zero", host.reasonOf(empty))
        assertEquals("corner.blank.negative", host.reasonOf(failed))
        assertEquals("corner.blank.ok_title", host.reasonOf(ready))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val empty = host.diagnose(CornerblankInput(20, 0, 120, stamp))
        val degraded = host.diagnose(CornerblankInput(15, 10, 120, stamp))
        val ready = host.diagnose(CornerblankInput(20, 10, 120, stamp))
        assertEquals("corner.blank.sug_check_thick", host.suggestionOf(empty))
        assertEquals("corner.blank.sug_lengthen", host.suggestionOf(degraded))
        assertEquals("corner.blank.sug_none", host.suggestionOf(ready))
    }

    @Test
    fun readyHasNoActionButOtherStatesDo() {
        val ready = host.diagnose(CornerblankInput(20, 10, 120, stamp))
        val degraded = host.diagnose(CornerblankInput(15, 10, 120, stamp))
        val empty = host.diagnose(CornerblankInput(20, 0, 120, stamp))
        val failed = host.diagnose(CornerblankInput(-1, 10, 120, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(degraded))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
    }

    @Test
    fun snapshotMsWorksForEveryState() {
        val empty = host.diagnose(CornerblankInput(20, 0, 120, stamp))
        val failed = host.diagnose(CornerblankInput(-1, 10, 120, stamp))
        val degraded = host.diagnose(CornerblankInput(15, 10, 120, stamp))
        assertEquals(stamp, host.snapshotMs(empty))
        assertEquals(stamp, host.snapshotMs(failed))
        assertEquals(stamp, host.snapshotMs(degraded))
    }

    @Test
    fun statsCountEachStateOnce() {
        val ready = CornerblankStats.of(host.diagnose(CornerblankInput(20, 10, 120, stamp)))
        val empty = CornerblankStats.of(host.diagnose(CornerblankInput(0, 10, 120, stamp)))
        val failed = CornerblankStats.of(host.diagnose(CornerblankInput(-1, 10, 120, stamp)))
        val degraded = CornerblankStats.of(host.diagnose(CornerblankInput(15, 10, 120, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        assertEquals(1, degraded.degradedCount)
    }

    @Test
    fun statsMergeSumsAllCounters() {
        val a = CornerblankStats(readyCount = 2, emptyCount = 1)
        val b = CornerblankStats(degradedCount = 1, failedCount = 1)
        val m = CornerblankStats.merge(a, b)
        assertEquals(5, m.total)
        assertEquals(2, m.readyCount)
        assertEquals(1, m.degradedCount)
        assertEquals(1, m.emptyCount)
        assertEquals(1, m.failedCount)
    }

    @Test
    fun stateOfNamesEveryState() {
        val ready = host.diagnose(CornerblankInput(20, 10, 120, stamp))
        val degraded = host.diagnose(CornerblankInput(15, 10, 120, stamp))
        val empty = host.diagnose(CornerblankInput(0, 10, 120, stamp))
        val failed = host.diagnose(CornerblankInput(-1, 10, 120, stamp))
        assertEquals(CornerblankStats.STATE_READY, CornerblankStats.stateOf(ready))
        assertEquals(CornerblankStats.STATE_DEGRADED, CornerblankStats.stateOf(degraded))
        assertEquals(CornerblankStats.STATE_EMPTY, CornerblankStats.stateOf(empty))
        assertEquals(CornerblankStats.STATE_FAILED, CornerblankStats.stateOf(failed))
    }
}
