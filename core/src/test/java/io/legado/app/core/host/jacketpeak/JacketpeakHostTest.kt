package io.legado.app.core.host.jacketpeak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 上沿对位契约：超出量、露内封判定、下移建议与非法/空态文案键，逐项断言。
 */
class JacketpeakHostTest {

    private val host = JacketpeakHost()
    private val stamp = 1733548800000L

    @Test
    fun flushTopStaysReadyWithZeroOverhang() {
        val r = host.diagnose(JacketpeakInput(200, 200, stamp))
        assertTrue(r is JacketpeakResult.Ready)
        val ready = r as JacketpeakResult.Ready
        assertEquals(0, ready.overhang)
        assertEquals(0, ready.suggestDown)
    }

    @Test
    fun slightOverhangStaysReady() {
        val r = host.diagnose(JacketpeakInput(205, 200, stamp))
        assertTrue(r is JacketpeakResult.Ready)
        val ready = r as JacketpeakResult.Ready
        assertEquals(5, ready.overhang)
        assertEquals(0, ready.suggestDown)
    }

    @Test
    fun overhangExactlySixStaysReady() {
        val r = host.diagnose(JacketpeakInput(206, 200, stamp))
        assertTrue(r is JacketpeakResult.Ready)
        assertEquals(6, (r as JacketpeakResult.Ready).overhang)
    }

    @Test
    fun overhangOverSixDegradesWithShiftDown() {
        val r = host.diagnose(JacketpeakInput(209, 200, stamp))
        assertTrue(r is JacketpeakResult.Degraded)
        val degraded = r as JacketpeakResult.Degraded
        assertEquals(9, degraded.overhang)
        assertEquals(3, degraded.suggestDown)
        assertEquals("jacket.peak.expose_inner", degraded.reasonKey)
        assertEquals("jacket.peak.sug_shift_down", degraded.suggestionKey)
    }

    @Test
    fun shortJacketIsReadyWithNegativeOverhang() {
        val r = host.diagnose(JacketpeakInput(196, 200, stamp))
        assertTrue(r is JacketpeakResult.Ready)
        val ready = r as JacketpeakResult.Ready
        assertEquals(-4, ready.overhang)
        assertEquals(0, ready.suggestDown)
    }

    @Test
    fun negativeJacketHeightFailsWithCheckInput() {
        val r = host.diagnose(JacketpeakInput(-1, 200, stamp))
        assertTrue(r is JacketpeakResult.Failed)
        val failed = r as JacketpeakResult.Failed
        assertEquals(1, failed.code)
        assertEquals("jacket.peak.negative", failed.reasonKey)
        assertEquals("jacket.peak.sug_check_input", failed.suggestionKey)
    }

    @Test
    fun negativeBookHeightFailsWithCheckInput() {
        val r = host.diagnose(JacketpeakInput(200, -2, stamp))
        assertTrue(r is JacketpeakResult.Failed)
        assertEquals(1, (r as JacketpeakResult.Failed).code)
    }

    @Test
    fun zeroBookHeightIsEmptyWithAddHeightSuggestion() {
        val r = host.diagnose(JacketpeakInput(200, 0, stamp))
        assertTrue(r is JacketpeakResult.Empty)
        val empty = r as JacketpeakResult.Empty
        assertEquals("jacket.peak.height_zero", empty.reasonKey)
        assertEquals("jacket.peak.sug_add_height", empty.suggestionKey)
    }

    @Test
    fun zeroJacketHeightReadyWithNegativeOverhang() {
        val r = host.diagnose(JacketpeakInput(0, 200, stamp))
        assertTrue(r is JacketpeakResult.Ready)
        val ready = r as JacketpeakResult.Ready
        assertEquals(-200, ready.overhang)
        assertEquals(0, ready.suggestDown)
    }

    @Test
    fun readyCarriesOkCopyKeys() {
        val r = host.diagnose(JacketpeakInput(200, 200, stamp))
        val ready = r as JacketpeakResult.Ready
        assertEquals("jacket.peak.ok_title", ready.titleKey)
        assertEquals("jacket.peak.ok_body", ready.bodyKey)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val ready = host.diagnose(JacketpeakInput(200, 200, stamp))
        val degraded = host.diagnose(JacketpeakInput(209, 200, stamp))
        val empty = host.diagnose(JacketpeakInput(200, 0, stamp))
        val failed = host.diagnose(JacketpeakInput(-1, 200, stamp))
        assertEquals("jacket.peak.ok_title", host.reasonOf(ready))
        assertEquals("jacket.peak.expose_inner", host.reasonOf(degraded))
        assertEquals("jacket.peak.height_zero", host.reasonOf(empty))
        assertEquals("jacket.peak.negative", host.reasonOf(failed))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val ready = host.diagnose(JacketpeakInput(200, 200, stamp))
        val degraded = host.diagnose(JacketpeakInput(209, 200, stamp))
        val empty = host.diagnose(JacketpeakInput(200, 0, stamp))
        val failed = host.diagnose(JacketpeakInput(-1, 200, stamp))
        assertEquals("jacket.peak.sug_none", host.suggestionOf(ready))
        assertEquals("jacket.peak.sug_shift_down", host.suggestionOf(degraded))
        assertEquals("jacket.peak.sug_add_height", host.suggestionOf(empty))
        assertEquals("jacket.peak.sug_check_input", host.suggestionOf(failed))
    }

    @Test
    fun readyHasNoActionButOtherStatesDo() {
        val ready = host.diagnose(JacketpeakInput(200, 200, stamp))
        val degraded = host.diagnose(JacketpeakInput(209, 200, stamp))
        val empty = host.diagnose(JacketpeakInput(200, 0, stamp))
        val failed = host.diagnose(JacketpeakInput(-1, 200, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(degraded))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
    }

    @Test
    fun statsOfAndMergeSumCounters() {
        val ready = JacketpeakStats.of(host.diagnose(JacketpeakInput(200, 200, stamp)))
        val degraded = JacketpeakStats.of(host.diagnose(JacketpeakInput(209, 200, stamp)))
        val empty = JacketpeakStats.of(host.diagnose(JacketpeakInput(200, 0, stamp)))
        val failed = JacketpeakStats.of(host.diagnose(JacketpeakInput(-1, 200, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, degraded.degradedCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        val merged = JacketpeakStats.merge(JacketpeakStats(readyCount = 3), degraded)
        assertEquals(4, merged.total)
        assertEquals(3, merged.readyCount)
        assertEquals(1, merged.degradedCount)
    }

    @Test
    fun snapshotMsEchoesStampForEveryState() {
        val ready = host.diagnose(JacketpeakInput(200, 200, stamp))
        val degraded = host.diagnose(JacketpeakInput(209, 200, stamp))
        val empty = host.diagnose(JacketpeakInput(200, 0, stamp))
        val failed = host.diagnose(JacketpeakInput(-1, 200, stamp))
        assertEquals(stamp, host.snapshotMs(ready))
        assertEquals(stamp, host.snapshotMs(degraded))
        assertEquals(stamp, host.snapshotMs(empty))
        assertEquals(stamp, host.snapshotMs(failed))
    }
}
