package io.legado.app.core.host.cornerguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 护角适配契约：够包判定、覆盖页数、建议边长与三空态文案键，逐项断言。
 */
class CornerguardHostTest {

    private val host = CornerguardHost()
    private val stamp = 1733548800000L

    @Test
    fun negativeSideFailsWithCheckInput() {
        val r = host.diagnose(CornerguardInput(-1, 10, stamp))
        assertTrue(r is CornerguardResult.Failed)
        val f = r as CornerguardResult.Failed
        assertEquals(1, f.code)
        assertEquals("corner.guard.negative", f.reasonKey)
        assertEquals("corner.guard.sug_check_input", f.suggestionKey)
    }

    @Test
    fun negativeThicknessFailsWithCheckInput() {
        val r = host.diagnose(CornerguardInput(20, -2, stamp))
        assertTrue(r is CornerguardResult.Failed)
        assertEquals(1, (r as CornerguardResult.Failed).code)
    }

    @Test
    fun zeroSideIsEmptyWithAddSideSuggestion() {
        val r = host.diagnose(CornerguardInput(0, 10, stamp))
        assertTrue(r is CornerguardResult.Empty)
        val e = r as CornerguardResult.Empty
        assertEquals("corner.guard.side_zero", e.reasonKey)
        assertEquals("corner.guard.sug_add_side", e.suggestionKey)
    }

    @Test
    fun zeroThicknessIsEmptyWithAddThickSuggestion() {
        val r = host.diagnose(CornerguardInput(20, 0, stamp))
        assertTrue(r is CornerguardResult.Empty)
        val e = r as CornerguardResult.Empty
        assertEquals("corner.guard.thick_zero", e.reasonKey)
        assertEquals("corner.guard.sug_add_thick", e.suggestionKey)
    }

    @Test
    fun readyComputesCoveragePagesAndEnoughWrap() {
        val r = host.diagnose(CornerguardInput(20, 4, stamp))
        assertTrue(r is CornerguardResult.Ready)
        val ready = r as CornerguardResult.Ready
        assertEquals(5, ready.coveragePages)
        assertTrue(ready.enoughWrap)
        assertEquals(20, ready.suggestedSide)
    }

    @Test
    fun thicknessExactlyHalfSideStaysReady() {
        val r = host.diagnose(CornerguardInput(20, 10, stamp))
        assertTrue(r is CornerguardResult.Ready)
        assertEquals(2, (r as CornerguardResult.Ready).coveragePages)
    }

    @Test
    fun thicknessOverHalfSideDegradesWithRequiredSide() {
        val r = host.diagnose(CornerguardInput(20, 11, stamp))
        assertTrue(r is CornerguardResult.Degraded)
        val d = r as CornerguardResult.Degraded
        assertEquals(1, d.coveragePages)
        assertEquals(22, d.suggestedSide)
        assertEquals("corner.guard.too_thick", d.reasonKey)
        assertEquals("corner.guard.sug_lengthen", d.suggestionKey)
    }

    @Test
    fun coveragePagesUseIntegerDivision() {
        val r = host.diagnose(CornerguardInput(25, 4, stamp))
        assertTrue(r is CornerguardResult.Ready)
        assertEquals(6, (r as CornerguardResult.Ready).coveragePages)
    }

    @Test
    fun ReadyCarriesOkCopyKeys() {
        val r = host.diagnose(CornerguardInput(20, 4, stamp))
        val ready = r as CornerguardResult.Ready
        assertEquals("corner.guard.ok_title", ready.titleKey)
        assertEquals("corner.guard.ok_body", ready.bodyKey)
    }

    @Test
    fun nowMsEchoedBackThroughDiagnosis() {
        val r = host.diagnose(CornerguardInput(20, 4, stamp))
        assertEquals(stamp, host.snapshotMs(r))
        assertEquals(stamp, (r as CornerguardResult.Ready).nowMs)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val empty = host.diagnose(CornerguardInput(0, 10, stamp))
        val failed = host.diagnose(CornerguardInput(20, -2, stamp))
        val ready = host.diagnose(CornerguardInput(20, 4, stamp))
        assertEquals("corner.guard.side_zero", host.reasonOf(empty))
        assertEquals("corner.guard.negative", host.reasonOf(failed))
        assertEquals("corner.guard.ok_title", host.reasonOf(ready))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val empty = host.diagnose(CornerguardInput(20, 0, stamp))
        val degraded = host.diagnose(CornerguardInput(20, 11, stamp))
        val ready = host.diagnose(CornerguardInput(20, 4, stamp))
        assertEquals("corner.guard.sug_add_thick", host.suggestionOf(empty))
        assertEquals("corner.guard.sug_lengthen", host.suggestionOf(degraded))
        assertEquals("corner.guard.sug_none", host.suggestionOf(ready))
    }

    @Test
    fun readyHasNoActionButOtherStatesDo() {
        val ready = host.diagnose(CornerguardInput(20, 4, stamp))
        val degraded = host.diagnose(CornerguardInput(20, 11, stamp))
        val empty = host.diagnose(CornerguardInput(0, 10, stamp))
        val failed = host.diagnose(CornerguardInput(-1, 10, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(degraded))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
    }

    @Test
    fun snapshotMsWorksForEveryState() {
        val empty = host.diagnose(CornerguardInput(0, 10, stamp))
        val failed = host.diagnose(CornerguardInput(20, -2, stamp))
        val degraded = host.diagnose(CornerguardInput(20, 11, stamp))
        assertEquals(stamp, host.snapshotMs(empty))
        assertEquals(stamp, host.snapshotMs(failed))
        assertEquals(stamp, host.snapshotMs(degraded))
    }

    @Test
    fun statsCountEachStateOnce() {
        val ready = CornerguardStats.of(host.diagnose(CornerguardInput(20, 4, stamp)))
        val empty = CornerguardStats.of(host.diagnose(CornerguardInput(0, 10, stamp)))
        val failed = CornerguardStats.of(host.diagnose(CornerguardInput(-1, 10, stamp)))
        val degraded = CornerguardStats.of(host.diagnose(CornerguardInput(20, 11, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        assertEquals(1, degraded.degradedCount)
    }

    @Test
    fun statsMergeSumsAllCounters() {
        val a = CornerguardStats(readyCount = 2, emptyCount = 1)
        val b = CornerguardStats(degradedCount = 1, failedCount = 1)
        val m = CornerguardStats.merge(a, b)
        assertEquals(5, m.total)
        assertEquals(2, m.readyCount)
        assertEquals(1, m.degradedCount)
        assertEquals(1, m.emptyCount)
        assertEquals(1, m.failedCount)
    }

    @Test
    fun stateOfNamesEveryState() {
        val ready = host.diagnose(CornerguardInput(20, 4, stamp))
        val degraded = host.diagnose(CornerguardInput(20, 11, stamp))
        val empty = host.diagnose(CornerguardInput(0, 10, stamp))
        val failed = host.diagnose(CornerguardInput(-1, 10, stamp))
        assertEquals(CornerguardStats.STATE_READY, CornerguardStats.stateOf(ready))
        assertEquals(CornerguardStats.STATE_DEGRADED, CornerguardStats.stateOf(degraded))
        assertEquals(CornerguardStats.STATE_EMPTY, CornerguardStats.stateOf(empty))
        assertEquals(CornerguardStats.STATE_FAILED, CornerguardStats.stateOf(failed))
    }
}
