package io.legado.app.core.host.sleevefit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 长度贴合契约：覆盖千分比、露脊判定与建议长逐项断言，覆盖正例、边界与非法输入。
 */
class SleevefitHostTest {

    private val host = SleevefitHost()
    private val stamp = 1733548800000L

    @Test
    fun negativeLengthFails() {
        val r = host.diagnose(SleevefitInput(-1, 200, stamp))
        assertTrue(r is SleevefitResult.Failed)
        assertEquals(1, (r as SleevefitResult.Failed).code)
        assertEquals("sleeve.fit.negative", r.reasonKey)
    }

    @Test
    fun negativeHeightFailsWithCheckSuggestion() {
        val r = host.diagnose(SleevefitInput(200, -2, stamp))
        assertTrue(r is SleevefitResult.Failed)
        assertEquals(1, (r as SleevefitResult.Failed).code)
        assertEquals("sleeve.fit.sug_check_input", r.suggestionKey)
    }

    @Test
    fun zeroHeightIsEmptyWithAddBookSuggestion() {
        val r = host.diagnose(SleevefitInput(200, 0, stamp))
        assertTrue(r is SleevefitResult.Empty)
        val e = r as SleevefitResult.Empty
        assertEquals("sleeve.fit.height_zero", e.reasonKey)
        assertEquals("sleeve.fit.sug_add_book", e.suggestionKey)
    }

    @Test
    fun fullCoverReadyAtThousandRatio() {
        val r = host.diagnose(SleevefitInput(200, 200, stamp))
        assertTrue(r is SleevefitResult.Ready)
        val ready = r as SleevefitResult.Ready
        assertEquals(1000, ready.ratio)
        assertFalse(ready.exposesSpine)
        assertEquals(180, ready.suggestedLength)
        assertEquals("sleeve.fit.sug_none", ready.suggestionKey)
    }

    @Test
    fun spineExposedDegradesAtSixHundredRatio() {
        val r = host.diagnose(SleevefitInput(120, 200, stamp))
        assertTrue(r is SleevefitResult.Degraded)
        val d = r as SleevefitResult.Degraded
        assertEquals(600, d.ratio)
        assertTrue(d.exposesSpine)
        assertEquals(180, d.suggestedLength)
        assertEquals("sleeve.fit.sug_extend", d.suggestionKey)
    }

    @Test
    fun boundaryEightHundredIsReady() {
        val r = host.diagnose(SleevefitInput(160, 200, stamp))
        assertTrue(r is SleevefitResult.Ready)
        assertEquals(800, (r as SleevefitResult.Ready).ratio)
    }

    @Test
    fun justBelowThresholdDegrades() {
        val r = host.diagnose(SleevefitInput(159, 200, stamp))
        assertTrue(r is SleevefitResult.Degraded)
        assertEquals(795, (r as SleevefitResult.Degraded).ratio)
    }

    @Test
    fun zeroLengthDegradesWithZeroRatio() {
        val r = host.diagnose(SleevefitInput(0, 200, stamp))
        assertTrue(r is SleevefitResult.Degraded)
        assertEquals(0, (r as SleevefitResult.Degraded).ratio)
    }

    @Test
    fun suggestedLengthTargetsNinetyPercent() {
        val r = host.diagnose(SleevefitInput(200, 200, stamp)) as SleevefitResult.Ready
        assertEquals(180, r.suggestedLength)
    }

    @Test
    fun ratioCappedAtThousandWhenLengthExceedsHeight() {
        val r = host.diagnose(SleevefitInput(240, 200, stamp)) as SleevefitResult.Ready
        assertEquals(1000, r.ratio)
    }

    @Test
    fun nowMsEchoedBackThroughDiagnosis() {
        val r = host.diagnose(SleevefitInput(200, 200, stamp))
        assertEquals(stamp, host.snapshotMs(r))
        assertEquals(stamp, (r as SleevefitResult.Ready).nowMs)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val empty = host.diagnose(SleevefitInput(200, 0, stamp))
        val failed = host.diagnose(SleevefitInput(-1, 200, stamp))
        val ready = host.diagnose(SleevefitInput(200, 200, stamp))
        assertEquals("sleeve.fit.height_zero", host.reasonOf(empty))
        assertEquals("sleeve.fit.negative", host.reasonOf(failed))
        assertEquals("sleeve.fit.ok_title", host.reasonOf(ready))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val degraded = host.diagnose(SleevefitInput(120, 200, stamp))
        val empty = host.diagnose(SleevefitInput(200, 0, stamp))
        assertEquals("sleeve.fit.sug_extend", host.suggestionOf(degraded))
        assertEquals("sleeve.fit.sug_add_book", host.suggestionOf(empty))
    }

    @Test
    fun readyHasNoActionButDegradedDoes() {
        val ready = host.diagnose(SleevefitInput(200, 200, stamp))
        val degraded = host.diagnose(SleevefitInput(120, 200, stamp))
        val empty = host.diagnose(SleevefitInput(200, 0, stamp))
        val failed = host.diagnose(SleevefitInput(-1, 200, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(degraded))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
    }

    @Test
    fun statsOfCountsEachStateOnce() {
        val ready = SleevefitStats.of(host.diagnose(SleevefitInput(200, 200, stamp)))
        val empty = SleevefitStats.of(host.diagnose(SleevefitInput(200, 0, stamp)))
        val failed = SleevefitStats.of(host.diagnose(SleevefitInput(-1, 200, stamp)))
        val degraded = SleevefitStats.of(host.diagnose(SleevefitInput(120, 200, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        assertEquals(1, degraded.degradedCount)
    }

    @Test
    fun statsMergeSumsAllCounters() {
        val a = SleevefitStats(readyCount = 2, emptyCount = 1)
        val b = SleevefitStats(degradedCount = 1, failedCount = 1)
        val m = SleevefitStats.merge(a, b)
        assertEquals(5, m.total)
        assertEquals(2, m.readyCount)
        assertEquals(1, m.degradedCount)
        assertEquals(1, m.emptyCount)
        assertEquals(1, m.failedCount)
    }

    @Test
    fun oddHeightRatioKeepsIntegerPerMille() {
        val r = host.diagnose(SleevefitInput(2, 3, stamp))
        assertTrue(r is SleevefitResult.Degraded)
        assertEquals(666, (r as SleevefitResult.Degraded).ratio)
    }
}
