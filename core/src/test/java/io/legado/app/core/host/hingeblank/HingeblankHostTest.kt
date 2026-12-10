package io.legado.app.core.host.hingeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压槽空态契约：槽深为零、封厚非法、轴长为零三态的文案键与建议逐项断言。
 */
class HingeblankHostTest {

    private val host = HingeblankHost()
    private val stamp = 1733548800000L

    @Test
    fun negativeGrooveFails() {
        val r = host.diagnose(HingeblankInput(-1, 4, 8, stamp))
        assertTrue(r is HingeblankResult.Failed)
        assertEquals(1, (r as HingeblankResult.Failed).code)
        assertEquals("hinge.blank.negative", r.reasonKey)
    }

    @Test
    fun negativeCoverFails() {
        val r = host.diagnose(HingeblankInput(5, -2, 8, stamp))
        assertTrue(r is HingeblankResult.Failed)
        assertEquals(1, (r as HingeblankResult.Failed).code)
        assertEquals("hinge.blank.sug_check_input", r.suggestionKey)
    }

    @Test
    fun negativeSpineFails() {
        val r = host.diagnose(HingeblankInput(5, 4, -3, stamp))
        assertTrue(r is HingeblankResult.Failed)
        assertEquals(1, (r as HingeblankResult.Failed).code)
        assertEquals("hinge.blank.negative", r.reasonKey)
    }

    @Test
    fun zeroCoverThicknessIllegalFails() {
        val r = host.diagnose(HingeblankInput(5, 0, 8, stamp))
        assertTrue(r is HingeblankResult.Failed)
        val f = r as HingeblankResult.Failed
        assertEquals(2, f.code)
        assertEquals("hinge.blank.cover_illegal", f.reasonKey)
        assertEquals("hinge.blank.sug_pick_cover", f.suggestionKey)
    }

    @Test
    fun zeroGrooveDepthIsEmptyWithCutGrooveSuggestion() {
        val r = host.diagnose(HingeblankInput(0, 4, 8, stamp))
        assertTrue(r is HingeblankResult.Empty)
        val e = r as HingeblankResult.Empty
        assertEquals("hinge.blank.groove_zero", e.reasonKey)
        assertEquals("hinge.blank.sug_cut_groove", e.suggestionKey)
    }

    @Test
    fun zeroSpineLengthIsEmptyWithSetSpineSuggestion() {
        val r = host.diagnose(HingeblankInput(5, 4, 0, stamp))
        assertTrue(r is HingeblankResult.Empty)
        val e = r as HingeblankResult.Empty
        assertEquals("hinge.blank.spine_zero", e.reasonKey)
        assertEquals("hinge.blank.sug_set_spine", e.suggestionKey)
    }

    @Test
    fun grooveZeroOutranksSpineZero() {
        val r = host.diagnose(HingeblankInput(0, 4, 0, stamp))
        assertTrue(r is HingeblankResult.Empty)
        assertEquals("hinge.blank.groove_zero", (r as HingeblankResult.Empty).reasonKey)
    }

    @Test
    fun shallowGrooveDegradesWithDeepenSuggestion() {
        val r = host.diagnose(HingeblankInput(4, 8, 8, stamp))
        assertTrue(r is HingeblankResult.Degraded)
        val d = r as HingeblankResult.Degraded
        assertEquals("hinge.blank.too_shallow", d.reasonKey)
        assertEquals("hinge.blank.sug_deepen", d.suggestionKey)
    }

    @Test
    fun boundaryDepthEqualsCoverIsReady() {
        val r = host.diagnose(HingeblankInput(8, 8, 8, stamp))
        assertTrue(r is HingeblankResult.Ready)
    }

    @Test
    fun deepGrooveAssemblesReadyCopy() {
        val r = host.diagnose(HingeblankInput(10, 8, 8, stamp))
        assertTrue(r is HingeblankResult.Ready)
        val ready = r as HingeblankResult.Ready
        assertEquals("hinge.blank.ok_title", ready.titleKey)
        assertEquals("hinge.blank.ok_body", ready.bodyKey)
        assertEquals("hinge.blank.sug_none", ready.suggestionKey)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val empty = host.diagnose(HingeblankInput(0, 4, 8, stamp))
        val failed = host.diagnose(HingeblankInput(5, 0, 8, stamp))
        val ready = host.diagnose(HingeblankInput(10, 8, 8, stamp))
        assertEquals("hinge.blank.groove_zero", host.reasonOf(empty))
        assertEquals("hinge.blank.cover_illegal", host.reasonOf(failed))
        assertEquals("hinge.blank.ok_title", host.reasonOf(ready))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val empty = host.diagnose(HingeblankInput(5, 4, 0, stamp))
        val degraded = host.diagnose(HingeblankInput(4, 8, 8, stamp))
        assertEquals("hinge.blank.sug_set_spine", host.suggestionOf(empty))
        assertEquals("hinge.blank.sug_deepen", host.suggestionOf(degraded))
    }

    @Test
    fun snapshotMsEchoesStampForEveryState() {
        val empty = host.diagnose(HingeblankInput(0, 4, 8, stamp))
        val failed = host.diagnose(HingeblankInput(5, 0, 8, stamp))
        val degraded = host.diagnose(HingeblankInput(4, 8, 8, stamp))
        val ready = host.diagnose(HingeblankInput(10, 8, 8, stamp))
        assertEquals(stamp, host.snapshotMs(empty))
        assertEquals(stamp, host.snapshotMs(failed))
        assertEquals(stamp, host.snapshotMs(degraded))
        assertEquals(stamp, host.snapshotMs(ready))
    }

    @Test
    fun readyHasNoActionButOthersDo() {
        val ready = host.diagnose(HingeblankInput(10, 8, 8, stamp))
        val empty = host.diagnose(HingeblankInput(0, 4, 8, stamp))
        val failed = host.diagnose(HingeblankInput(5, 0, 8, stamp))
        val degraded = host.diagnose(HingeblankInput(4, 8, 8, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
        assertTrue(host.hasAction(degraded))
    }

    @Test
    fun statsOfCountsEachStateOnce() {
        val ready = HingeblankStats.of(host.diagnose(HingeblankInput(10, 8, 8, stamp)))
        val empty = HingeblankStats.of(host.diagnose(HingeblankInput(0, 4, 8, stamp)))
        val failed = HingeblankStats.of(host.diagnose(HingeblankInput(5, 0, 8, stamp)))
        val degraded = HingeblankStats.of(host.diagnose(HingeblankInput(4, 8, 8, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        assertEquals(1, degraded.degradedCount)
    }

    @Test
    fun statsMergeSumsAllCounters() {
        val a = HingeblankStats(readyCount = 2, emptyCount = 1)
        val b = HingeblankStats(degradedCount = 1, failedCount = 1)
        val m = HingeblankStats.merge(a, b)
        assertEquals(5, m.total)
        assertEquals(2, m.readyCount)
        assertEquals(1, m.degradedCount)
        assertEquals(1, m.emptyCount)
        assertEquals(1, m.failedCount)
    }

    // 对账 · 状态名回查：四态各自映射到固定状态串。
    @Test
    fun stateOfMapsEachState() {
        assertEquals("Ready", HingeblankStats.stateOf(host.diagnose(HingeblankInput(10, 8, 8, stamp))))
        assertEquals("Degraded", HingeblankStats.stateOf(host.diagnose(HingeblankInput(4, 8, 8, stamp))))
        assertEquals("Empty", HingeblankStats.stateOf(host.diagnose(HingeblankInput(0, 4, 8, stamp))))
        assertEquals("Failed", HingeblankStats.stateOf(host.diagnose(HingeblankInput(5, 0, 8, stamp))))
    }

    // 对账 · 单态统计总数为一。
    @Test
    fun singleStateStatsTotalOne() {
        val s = HingeblankStats.of(host.diagnose(HingeblankInput(10, 8, 8, stamp)))
        assertEquals(1, s.total)
    }
}
