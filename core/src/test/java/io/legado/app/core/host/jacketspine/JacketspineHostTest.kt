package io.legado.app.core.host.jacketspine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书脊压脊契约：脊宽余量、压脊线判定、脊线偏移与非法/空态文案键，逐项断言。
 */
class JacketspineHostTest {

    private val host = JacketspineHost()
    private val stamp = 1733548800000L

    @Test
    fun wideSpineStaysReadyWithSpareAndOffset() {
        val r = host.diagnose(JacketspineInput(60, 4, stamp))
        assertTrue(r is JacketspineResult.Ready)
        val ready = r as JacketspineResult.Ready
        assertEquals(15, ready.sheets)
        assertEquals(52, ready.spare)
        assertEquals(26, ready.lineOffset)
    }

    @Test
    fun sheetsUseIntegerDivision() {
        val r = host.diagnose(JacketspineInput(37, 4, stamp))
        assertTrue(r is JacketspineResult.Ready)
        assertEquals(9, (r as JacketspineResult.Ready).sheets)
    }

    @Test
    fun tightSpineDegradesWithCreaseSuggestion() {
        val r = host.diagnose(JacketspineInput(20, 4, stamp))
        assertTrue(r is JacketspineResult.Degraded)
        val degraded = r as JacketspineResult.Degraded
        assertEquals(5, degraded.sheets)
        assertEquals(12, degraded.spare)
        assertEquals(6, degraded.lineOffset)
        assertEquals("jacket.spine.tight", degraded.reasonKey)
        assertEquals("jacket.spine.sug_crease", degraded.suggestionKey)
    }

    @Test
    fun spareAboveThresholdStaysReady() {
        val r = host.diagnose(JacketspineInput(21, 4, stamp))
        assertTrue(r is JacketspineResult.Ready)
        assertEquals(13, (r as JacketspineResult.Ready).spare)
    }

    @Test
    fun zeroPaperThicknessFailsWithAddPaperSuggestion() {
        val r = host.diagnose(JacketspineInput(60, 0, stamp))
        assertTrue(r is JacketspineResult.Failed)
        val failed = r as JacketspineResult.Failed
        assertEquals(2, failed.code)
        assertEquals("jacket.spine.paper_zero", failed.reasonKey)
        assertEquals("jacket.spine.sug_add_paper", failed.suggestionKey)
    }

    @Test
    fun negativeSpineWidthFailsWithCheckInput() {
        val r = host.diagnose(JacketspineInput(-1, 4, stamp))
        assertTrue(r is JacketspineResult.Failed)
        val failed = r as JacketspineResult.Failed
        assertEquals(1, failed.code)
        assertEquals("jacket.spine.negative", failed.reasonKey)
    }

    @Test
    fun negativePaperThicknessFailsWithPaperZeroKey() {
        val r = host.diagnose(JacketspineInput(60, -3, stamp))
        assertTrue(r is JacketspineResult.Failed)
        assertEquals(2, (r as JacketspineResult.Failed).code)
    }

    @Test
    fun zeroSpineWidthIsEmptyWithAddWidthSuggestion() {
        val r = host.diagnose(JacketspineInput(0, 4, stamp))
        assertTrue(r is JacketspineResult.Empty)
        val empty = r as JacketspineResult.Empty
        assertEquals("jacket.spine.width_zero", empty.reasonKey)
        assertEquals("jacket.spine.sug_add_width", empty.suggestionKey)
    }

    @Test
    fun lineOffsetIsHalfSpare() {
        val r = host.diagnose(JacketspineInput(23, 4, stamp))
        val ready = r as JacketspineResult.Ready
        assertEquals(15, ready.spare)
        assertEquals(7, ready.lineOffset)
    }

    @Test
    fun readyCarriesOkCopyKeys() {
        val r = host.diagnose(JacketspineInput(60, 4, stamp))
        val ready = r as JacketspineResult.Ready
        assertEquals("jacket.spine.ok_title", ready.titleKey)
        assertEquals("jacket.spine.ok_body", ready.bodyKey)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val ready = host.diagnose(JacketspineInput(60, 4, stamp))
        val degraded = host.diagnose(JacketspineInput(20, 4, stamp))
        val empty = host.diagnose(JacketspineInput(0, 4, stamp))
        val failed = host.diagnose(JacketspineInput(-1, 4, stamp))
        assertEquals("jacket.spine.ok_title", host.reasonOf(ready))
        assertEquals("jacket.spine.tight", host.reasonOf(degraded))
        assertEquals("jacket.spine.width_zero", host.reasonOf(empty))
        assertEquals("jacket.spine.negative", host.reasonOf(failed))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val ready = host.diagnose(JacketspineInput(60, 4, stamp))
        val degraded = host.diagnose(JacketspineInput(20, 4, stamp))
        val empty = host.diagnose(JacketspineInput(0, 4, stamp))
        val failed = host.diagnose(JacketspineInput(60, 0, stamp))
        assertEquals("jacket.spine.sug_none", host.suggestionOf(ready))
        assertEquals("jacket.spine.sug_crease", host.suggestionOf(degraded))
        assertEquals("jacket.spine.sug_add_width", host.suggestionOf(empty))
        assertEquals("jacket.spine.sug_add_paper", host.suggestionOf(failed))
    }

    @Test
    fun readyHasNoActionButOtherStatesDo() {
        val ready = host.diagnose(JacketspineInput(60, 4, stamp))
        val degraded = host.diagnose(JacketspineInput(20, 4, stamp))
        val empty = host.diagnose(JacketspineInput(0, 4, stamp))
        val failed = host.diagnose(JacketspineInput(-1, 4, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(degraded))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
    }

    @Test
    fun statsOfAndMergeSumCounters() {
        val ready = JacketspineStats.of(host.diagnose(JacketspineInput(60, 4, stamp)))
        val degraded = JacketspineStats.of(host.diagnose(JacketspineInput(20, 4, stamp)))
        val empty = JacketspineStats.of(host.diagnose(JacketspineInput(0, 4, stamp)))
        val failed = JacketspineStats.of(host.diagnose(JacketspineInput(-1, 4, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, degraded.degradedCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        val merged = JacketspineStats.merge(JacketspineStats(emptyCount = 2), failed)
        assertEquals(3, merged.total)
        assertEquals(2, merged.emptyCount)
        assertEquals(1, merged.failedCount)
    }

    @Test
    fun snapshotMsEchoesStampForEveryState() {
        val ready = host.diagnose(JacketspineInput(60, 4, stamp))
        val degraded = host.diagnose(JacketspineInput(20, 4, stamp))
        val empty = host.diagnose(JacketspineInput(0, 4, stamp))
        val failed = host.diagnose(JacketspineInput(-1, 4, stamp))
        assertEquals(stamp, host.snapshotMs(ready))
        assertEquals(stamp, host.snapshotMs(degraded))
        assertEquals(stamp, host.snapshotMs(empty))
        assertEquals(stamp, host.snapshotMs(failed))
    }
}
