package io.legado.app.core.host.jacketblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 护封空态契约：封宽为零 / 书厚非法 / 书高为零三态文案键、优先级与建议，逐项断言。
 */
class JacketblankHostTest {

    private val host = JacketblankHost()
    private val stamp = 1733548800000L

    @Test
    fun zeroWidthIsEmptyWithAddWidthSuggestion() {
        val r = host.diagnose(JacketblankInput(0, 20, 200, stamp))
        assertTrue(r is JacketblankResult.Empty)
        val empty = r as JacketblankResult.Empty
        assertEquals("zero_width", empty.caseKey)
        assertEquals("jacket.blank.zero_width", empty.reasonKey)
        assertEquals("jacket.blank.sug_add_width", empty.suggestionKey)
    }

    @Test
    fun illegalThicknessIsFailedWithCheckThickness() {
        val r = host.diagnose(JacketblankInput(150, -3, 200, stamp))
        assertTrue(r is JacketblankResult.Failed)
        val failed = r as JacketblankResult.Failed
        assertEquals(1, failed.code)
        assertEquals("illegal_thickness", failed.caseKey)
        assertEquals("jacket.blank.illegal_thickness", failed.reasonKey)
        assertEquals("jacket.blank.sug_check_thickness", failed.suggestionKey)
    }

    @Test
    fun zeroHeightIsEmptyWithAddHeightSuggestion() {
        val r = host.diagnose(JacketblankInput(150, 20, 0, stamp))
        assertTrue(r is JacketblankResult.Empty)
        val empty = r as JacketblankResult.Empty
        assertEquals("zero_height", empty.caseKey)
        assertEquals("jacket.blank.zero_height", empty.reasonKey)
        assertEquals("jacket.blank.sug_add_height", empty.suggestionKey)
    }

    @Test
    fun validInputIsReadyWithOkKeys() {
        val r = host.diagnose(JacketblankInput(150, 20, 200, stamp))
        assertTrue(r is JacketblankResult.Ready)
        val ready = r as JacketblankResult.Ready
        assertEquals("jacket.blank.ok_title", ready.titleKey)
        assertEquals("jacket.blank.ok_body", ready.bodyKey)
    }

    @Test
    fun zeroThicknessIsValidReady() {
        val r = host.diagnose(JacketblankInput(150, 0, 200, stamp))
        assertTrue(r is JacketblankResult.Ready)
        assertEquals(150, (r as JacketblankResult.Ready).coverW)
    }

    @Test
    fun widthZeroBeatsIllegalThickness() {
        val r = host.diagnose(JacketblankInput(0, -3, 200, stamp))
        assertTrue(r is JacketblankResult.Empty)
        assertEquals("zero_width", (r as JacketblankResult.Empty).caseKey)
    }

    @Test
    fun illegalThicknessBeatsZeroHeight() {
        val r = host.diagnose(JacketblankInput(150, -3, 0, stamp))
        assertTrue(r is JacketblankResult.Failed)
        assertEquals("illegal_thickness", (r as JacketblankResult.Failed).caseKey)
    }

    @Test
    fun negativeHeightFailsWithIllegalHeightCase() {
        val r = host.diagnose(JacketblankInput(150, 20, -4, stamp))
        assertTrue(r is JacketblankResult.Failed)
        val failed = r as JacketblankResult.Failed
        assertEquals(2, failed.code)
        assertEquals("illegal_height", failed.caseKey)
        assertEquals("jacket.blank.height_negative", failed.reasonKey)
        assertEquals("jacket.blank.sug_check_input", failed.suggestionKey)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val ready = host.diagnose(JacketblankInput(150, 20, 200, stamp))
        val emptyWidth = host.diagnose(JacketblankInput(0, 20, 200, stamp))
        val emptyHeight = host.diagnose(JacketblankInput(150, 20, 0, stamp))
        val failed = host.diagnose(JacketblankInput(150, -3, 200, stamp))
        assertEquals("jacket.blank.ok_title", host.reasonOf(ready))
        assertEquals("jacket.blank.zero_width", host.reasonOf(emptyWidth))
        assertEquals("jacket.blank.zero_height", host.reasonOf(emptyHeight))
        assertEquals("jacket.blank.illegal_thickness", host.reasonOf(failed))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val ready = host.diagnose(JacketblankInput(150, 20, 200, stamp))
        val emptyWidth = host.diagnose(JacketblankInput(0, 20, 200, stamp))
        val emptyHeight = host.diagnose(JacketblankInput(150, 20, 0, stamp))
        val failed = host.diagnose(JacketblankInput(150, -3, 200, stamp))
        assertEquals("jacket.blank.sug_none", host.suggestionOf(ready))
        assertEquals("jacket.blank.sug_add_width", host.suggestionOf(emptyWidth))
        assertEquals("jacket.blank.sug_add_height", host.suggestionOf(emptyHeight))
        assertEquals("jacket.blank.sug_check_thickness", host.suggestionOf(failed))
    }

    @Test
    fun readyHasNoActionButOtherStatesDo() {
        val ready = host.diagnose(JacketblankInput(150, 20, 200, stamp))
        val empty = host.diagnose(JacketblankInput(0, 20, 200, stamp))
        val failed = host.diagnose(JacketblankInput(150, -3, 200, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
    }

    @Test
    fun statsOfAndMergeSumCounters() {
        val ready = JacketblankStats.of(host.diagnose(JacketblankInput(150, 20, 200, stamp)))
        val empty = JacketblankStats.of(host.diagnose(JacketblankInput(0, 20, 200, stamp)))
        val failed = JacketblankStats.of(host.diagnose(JacketblankInput(150, -3, 200, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        val merged = JacketblankStats.merge(JacketblankStats(readyCount = 2), JacketblankStats(emptyCount = 2))
        assertEquals(4, merged.total)
        assertEquals(2, merged.readyCount)
        assertEquals(2, merged.emptyCount)
    }

    @Test
    fun snapshotMsEchoesStampForEveryState() {
        val ready = host.diagnose(JacketblankInput(150, 20, 200, stamp))
        val empty = host.diagnose(JacketblankInput(0, 20, 200, stamp))
        val failed = host.diagnose(JacketblankInput(150, -3, 200, stamp))
        assertEquals(stamp, host.snapshotMs(ready))
        assertEquals(stamp, host.snapshotMs(empty))
        assertEquals(stamp, host.snapshotMs(failed))
    }

    @Test
    fun repeatedDiagnoseIsPure() {
        val first = host.diagnose(JacketblankInput(150, 20, 200, stamp))
        val second = host.diagnose(JacketblankInput(150, 20, 200, stamp))
        assertEquals(host.reasonOf(first), host.reasonOf(second))
        assertEquals(host.suggestionOf(first), host.suggestionOf(second))
    }

    @Test
    fun readyEchoesInputBack() {
        val r = host.diagnose(JacketblankInput(150, 20, 200, stamp))
        val ready = r as JacketblankResult.Ready
        assertEquals(150, ready.coverW)
        assertEquals(20, ready.bookThick)
        assertEquals(200, ready.bookH)
    }
}
