package io.legado.app.core.host.sleevegrip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 束带夹紧契约：夹紧力、压变形判定与建议张力逐项断言，覆盖正例、边界与非法输入。
 */
class SleevegripHostTest {

    private val host = SleevegripHost()
    private val stamp = 1733548800000L

    @Test
    fun negativeTensionFailsWithRangeCode() {
        val r = host.diagnose(SleevegripInput(-1, 100, stamp))
        assertTrue(r is SleevegripResult.Failed)
        assertEquals(1, (r as SleevegripResult.Failed).code)
        assertEquals("sleeve.grip.tension_range", r.reasonKey)
    }

    @Test
    fun tensionOverThousandFailsWithRangeCode() {
        val r = host.diagnose(SleevegripInput(1001, 100, stamp))
        assertTrue(r is SleevegripResult.Failed)
        assertEquals(1, (r as SleevegripResult.Failed).code)
        assertEquals("sleeve.grip.sug_pick_tension", r.suggestionKey)
    }

    @Test
    fun negativePagesFailsWithPagesCode() {
        val r = host.diagnose(SleevegripInput(500, -3, stamp))
        assertTrue(r is SleevegripResult.Failed)
        assertEquals(2, (r as SleevegripResult.Failed).code)
        assertEquals("sleeve.grip.pages_negative", r.reasonKey)
        assertEquals("sleeve.grip.sug_check_pages", r.suggestionKey)
    }

    @Test
    fun zeroPagesIsEmptyWithAddBookSuggestion() {
        val r = host.diagnose(SleevegripInput(500, 0, stamp))
        assertTrue(r is SleevegripResult.Empty)
        val e = r as SleevegripResult.Empty
        assertEquals("sleeve.grip.pages_zero", e.reasonKey)
        assertEquals("sleeve.grip.sug_add_book", e.suggestionKey)
    }

    @Test
    fun safeTensionReadyWithComputedForce() {
        val r = host.diagnose(SleevegripInput(500, 300, stamp))
        assertTrue(r is SleevegripResult.Ready)
        val ready = r as SleevegripResult.Ready
        assertEquals(1500, ready.force)
        assertEquals(800, ready.suggestedTension)
        assertEquals("sleeve.grip.sug_none", ready.suggestionKey)
    }

    @Test
    fun deformedOverThresholdDegradesWithLoosenSuggestion() {
        val r = host.diagnose(SleevegripInput(900, 300, stamp))
        assertTrue(r is SleevegripResult.Degraded)
        val d = r as SleevegripResult.Degraded
        assertEquals(2700, d.force)
        assertEquals(800, d.suggestedTension)
        assertEquals("sleeve.grip.deform", d.reasonKey)
        assertEquals("sleeve.grip.sug_loosen", d.suggestionKey)
    }

    @Test
    fun boundaryEightHundredFiftyIsReady() {
        val r = host.diagnose(SleevegripInput(850, 300, stamp))
        assertTrue(r is SleevegripResult.Ready)
    }

    @Test
    fun boundaryEightHundredFiftyOneDegrades() {
        val r = host.diagnose(SleevegripInput(851, 300, stamp))
        assertTrue(r is SleevegripResult.Degraded)
    }

    @Test
    fun heavyBookSuggestsLowerTension() {
        val r = host.diagnose(SleevegripInput(500, 700, stamp)) as SleevegripResult.Ready
        assertEquals(3500, r.force)
        assertEquals(650, r.suggestedTension)
    }

    @Test
    fun lightBookSuggestsStandardTension() {
        val r = host.diagnose(SleevegripInput(500, 300, stamp)) as SleevegripResult.Ready
        assertEquals(800, r.suggestedTension)
    }

    @Test
    fun forceIntegerDivisionDropsRemainder() {
        val r = host.diagnose(SleevegripInput(333, 100, stamp)) as SleevegripResult.Ready
        assertEquals(333, r.force)
    }

    @Test
    fun zeroTensionReadyWithZeroForce() {
        val r = host.diagnose(SleevegripInput(0, 10, stamp))
        assertTrue(r is SleevegripResult.Ready)
        assertEquals(0, (r as SleevegripResult.Ready).force)
    }

    @Test
    fun nowMsEchoedBackThroughDiagnosis() {
        val r = host.diagnose(SleevegripInput(500, 300, stamp))
        assertEquals(stamp, host.snapshotMs(r))
        assertEquals(stamp, (r as SleevegripResult.Ready).nowMs)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val empty = host.diagnose(SleevegripInput(500, 0, stamp))
        val failed = host.diagnose(SleevegripInput(-1, 100, stamp))
        val ready = host.diagnose(SleevegripInput(500, 300, stamp))
        assertEquals("sleeve.grip.pages_zero", host.reasonOf(empty))
        assertEquals("sleeve.grip.tension_range", host.reasonOf(failed))
        assertEquals("sleeve.grip.ok_title", host.reasonOf(ready))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val degraded = host.diagnose(SleevegripInput(900, 300, stamp))
        val empty = host.diagnose(SleevegripInput(500, 0, stamp))
        assertEquals("sleeve.grip.sug_loosen", host.suggestionOf(degraded))
        assertEquals("sleeve.grip.sug_add_book", host.suggestionOf(empty))
    }

    @Test
    fun readyHasNoActionButDegradedDoes() {
        val ready = host.diagnose(SleevegripInput(500, 300, stamp))
        val degraded = host.diagnose(SleevegripInput(900, 300, stamp))
        val empty = host.diagnose(SleevegripInput(500, 0, stamp))
        val failed = host.diagnose(SleevegripInput(-1, 100, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(degraded))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
    }

    @Test
    fun statsOfCountsEachStateOnce() {
        val ready = SleevegripStats.of(host.diagnose(SleevegripInput(500, 300, stamp)))
        val empty = SleevegripStats.of(host.diagnose(SleevegripInput(500, 0, stamp)))
        val failed = SleevegripStats.of(host.diagnose(SleevegripInput(-1, 100, stamp)))
        val degraded = SleevegripStats.of(host.diagnose(SleevegripInput(900, 300, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        assertEquals(1, degraded.degradedCount)
    }

    @Test
    fun statsMergeSumsAllCounters() {
        val a = SleevegripStats(readyCount = 2, emptyCount = 1)
        val b = SleevegripStats(degradedCount = 1, failedCount = 1)
        val m = SleevegripStats.merge(a, b)
        assertEquals(5, m.total)
        assertEquals(2, m.readyCount)
        assertEquals(1, m.degradedCount)
        assertEquals(1, m.emptyCount)
        assertEquals(1, m.failedCount)
    }

    @Test
    fun forceWithSinglePageKeepsIntegerScale() {
        // tension=1000>DEFORM_THRESHOLD=850 主件落 Degraded（压变形）；force=tension×pages/FORCE_DIVISOR=1000×1/100=10（Host.kt:35,37-44,107-108）。
        val r = host.diagnose(SleevegripInput(1000, 1, stamp)) as SleevegripResult.Degraded
        assertEquals(10, r.force)
    }
}
