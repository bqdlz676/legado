package io.legado.app.core.host.bindblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 装订空态契约：帖数零、页数零、线径非法三态的文案键与建议，逐项断言。
 */
class BindblankHostTest {

    private val host = BindblankHost()
    private val stamp = 1733548800000L

    @Test
    fun negativeQuireFails() {
        val r = host.diagnose(BindblankInput(-1, 16, 20, stamp))
        assertTrue(r is BindblankResult.Failed)
        assertEquals(1, (r as BindblankResult.Failed).code)
        assertEquals("bind.blank.negative", r.reasonKey)
    }

    @Test
    fun negativePagesFails() {
        val r = host.diagnose(BindblankInput(4, -2, 20, stamp))
        assertTrue(r is BindblankResult.Failed)
        assertEquals(1, (r as BindblankResult.Failed).code)
        assertEquals("bind.blank.sug_check_input", r.suggestionKey)
    }

    @Test
    fun zeroThreadDiameterFails() {
        val r = host.diagnose(BindblankInput(4, 16, 0, stamp))
        assertTrue(r is BindblankResult.Failed)
        assertEquals(2, (r as BindblankResult.Failed).code)
        assertEquals("bind.blank.thread_illegal", r.reasonKey)
    }

    @Test
    fun negativeThreadDiameterFailsWithPickSuggestion() {
        val r = host.diagnose(BindblankInput(4, 16, -8, stamp)) as BindblankResult.Failed
        assertEquals(2, r.code)
        assertEquals("bind.blank.sug_pick_thread", r.suggestionKey)
    }

    @Test
    fun zeroQuireIsEmptyWithAddQuireSuggestion() {
        val r = host.diagnose(BindblankInput(0, 16, 20, stamp))
        assertTrue(r is BindblankResult.Empty)
        val e = r as BindblankResult.Empty
        assertEquals("bind.blank.quire_zero", e.reasonKey)
        assertEquals("bind.blank.sug_add_quire", e.suggestionKey)
    }

    @Test
    fun zeroPageIsEmptyWithAddPageSuggestion() {
        val r = host.diagnose(BindblankInput(4, 0, 20, stamp))
        assertTrue(r is BindblankResult.Empty)
        val e = r as BindblankResult.Empty
        assertEquals("bind.blank.page_zero", e.reasonKey)
        assertEquals("bind.blank.sug_add_page", e.suggestionKey)
    }

    @Test
    fun tooThickSignatureDegradesWithSplitSuggestion() {
        val r = host.diagnose(BindblankInput(4, 40, 20, stamp))
        assertTrue(r is BindblankResult.Degraded)
        val d = r as BindblankResult.Degraded
        assertEquals("bind.blank.too_thick", d.reasonKey)
        assertEquals("bind.blank.sug_split_sig", d.suggestionKey)
    }

    @Test
    fun validInputAssemblesReadyCopy() {
        val r = host.diagnose(BindblankInput(4, 16, 20, stamp))
        assertTrue(r is BindblankResult.Ready)
        val ready = r as BindblankResult.Ready
        assertEquals("bind.blank.ok_title", ready.titleKey)
        assertEquals("bind.blank.ok_body", ready.bodyKey)
        assertEquals("bind.blank.sug_none", ready.suggestionKey)
    }

    @Test
    fun thickBoundaryAtThirtyTwoIsReady() {
        val r = host.diagnose(BindblankInput(4, 32, 20, stamp))
        assertTrue(r is BindblankResult.Ready)
    }

    @Test
    fun nowMsEchoedBackThroughDiagnosis() {
        val r = host.diagnose(BindblankInput(4, 16, 20, stamp))
        assertEquals(stamp, host.snapshotMs(r))
        assertEquals(stamp, (r as BindblankResult.Ready).nowMs)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val empty = host.diagnose(BindblankInput(0, 16, 20, stamp))
        val failed = host.diagnose(BindblankInput(4, 16, 0, stamp))
        val ready = host.diagnose(BindblankInput(4, 16, 20, stamp))
        assertEquals("bind.blank.quire_zero", host.reasonOf(empty))
        assertEquals("bind.blank.thread_illegal", host.reasonOf(failed))
        assertEquals("bind.blank.ok_title", host.reasonOf(ready))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val empty = host.diagnose(BindblankInput(4, 0, 20, stamp))
        val degraded = host.diagnose(BindblankInput(4, 40, 20, stamp))
        assertEquals("bind.blank.sug_add_page", host.suggestionOf(empty))
        assertEquals("bind.blank.sug_split_sig", host.suggestionOf(degraded))
    }

    @Test
    fun readyHasNoActionButEmptyDoes() {
        val ready = host.diagnose(BindblankInput(4, 16, 20, stamp))
        val empty = host.diagnose(BindblankInput(0, 16, 20, stamp))
        val failed = host.diagnose(BindblankInput(4, 16, 0, stamp))
        val degraded = host.diagnose(BindblankInput(4, 40, 20, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
        assertTrue(host.hasAction(degraded))
    }

    @Test
    fun snapshotMsWorksForEveryState() {
        val empty = host.diagnose(BindblankInput(0, 16, 20, stamp))
        val failed = host.diagnose(BindblankInput(4, 16, 0, stamp))
        val degraded = host.diagnose(BindblankInput(4, 40, 20, stamp))
        assertEquals(stamp, host.snapshotMs(empty))
        assertEquals(stamp, host.snapshotMs(failed))
        assertEquals(stamp, host.snapshotMs(degraded))
    }

    @Test
    fun statsCountEachStateOnce() {
        val ready = BindblankStats.of(host.diagnose(BindblankInput(4, 16, 20, stamp)))
        val empty = BindblankStats.of(host.diagnose(BindblankInput(0, 16, 20, stamp)))
        val failed = BindblankStats.of(host.diagnose(BindblankInput(4, 16, 0, stamp)))
        val degraded = BindblankStats.of(host.diagnose(BindblankInput(4, 40, 20, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        assertEquals(1, degraded.degradedCount)
    }

    @Test
    fun statsMergeSumsAllCounters() {
        val a = BindblankStats(readyCount = 2, emptyCount = 1)
        val b = BindblankStats(degradedCount = 1, failedCount = 1)
        val m = BindblankStats.merge(a, b)
        assertEquals(5, m.total)
        assertEquals(2, m.readyCount)
        assertEquals(1, m.degradedCount)
        assertEquals(1, m.emptyCount)
        assertEquals(1, m.failedCount)
    }
}
