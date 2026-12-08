package io.legado.app.core.host.hingealign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 两半对齐契约：错位像素、重压判定与建议压力逐项断言，覆盖正例、边界与非法输入。
 */
class HingealignHostTest {

    private val host = HingealignHost()
    private val stamp = 1733548800000L

    @Test
    fun negativeDeviationFails() {
        val r = host.diagnose(HingealignInput(-1, 300, stamp))
        assertTrue(r is HingealignResult.Failed)
        assertEquals(1, (r as HingealignResult.Failed).code)
        assertEquals("hinge.align.negative", r.reasonKey)
    }

    @Test
    fun negativePageWidthFails() {
        val r = host.diagnose(HingealignInput(1, -2, stamp))
        assertTrue(r is HingealignResult.Failed)
        assertEquals(1, (r as HingealignResult.Failed).code)
        assertEquals("hinge.align.sug_check_input", r.suggestionKey)
    }

    @Test
    fun zeroPageWidthIsEmpty() {
        val r = host.diagnose(HingealignInput(1, 0, stamp))
        assertTrue(r is HingealignResult.Empty)
        val e = r as HingealignResult.Empty
        assertEquals("hinge.align.width_zero", e.reasonKey)
        assertEquals("hinge.align.sug_set_width", e.suggestionKey)
    }

    @Test
    fun readyCaseComputesMisalignThreePx() {
        val r = host.diagnose(HingealignInput(1, 300, stamp))
        assertTrue(r is HingealignResult.Ready)
        val ready = r as HingealignResult.Ready
        assertEquals(3, ready.misalignPx)
        assertEquals(0, ready.suggestedPressure)
        assertEquals("hinge.align.ok_title", ready.titleKey)
        assertEquals("hinge.align.sug_none", ready.suggestionKey)
    }

    @Test
    fun boundaryDeviationTwoIsReady() {
        val r = host.diagnose(HingealignInput(2, 300, stamp))
        assertTrue(r is HingealignResult.Ready)
        val ready = r as HingealignResult.Ready
        assertEquals(6, ready.misalignPx)
        assertEquals(0, ready.suggestedPressure)
    }

    @Test
    fun looseDeviationThreeDegradesPressureSix() {
        val r = host.diagnose(HingealignInput(3, 300, stamp))
        assertTrue(r is HingealignResult.Degraded)
        val d = r as HingealignResult.Degraded
        assertEquals(9, d.misalignPx)
        assertEquals(6, d.suggestedPressure)
        assertEquals("hinge.align.loose", d.reasonKey)
        assertEquals("hinge.align.sug_press_again", d.suggestionKey)
    }

    @Test
    fun largeDeviationPressuresCappedAtTen() {
        val r = host.diagnose(HingealignInput(12, 300, stamp))
        assertTrue(r is HingealignResult.Degraded)
        val d = r as HingealignResult.Degraded
        assertEquals(36, d.misalignPx)
        assertEquals(10, d.suggestedPressure)
    }

    @Test
    fun mediumDeviationOnNarrowWidth() {
        val r = host.diagnose(HingealignInput(5, 100, stamp))
        assertTrue(r is HingealignResult.Degraded)
        val d = r as HingealignResult.Degraded
        assertEquals(5, d.misalignPx)
        assertEquals(8, d.suggestedPressure)
    }

    @Test
    fun zeroDeviationHasZeroMisalign() {
        val r = host.diagnose(HingealignInput(0, 300, stamp))
        assertTrue(r is HingealignResult.Ready)
        val ready = r as HingealignResult.Ready
        assertEquals(0, ready.misalignPx)
        assertEquals(0, ready.suggestedPressure)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val empty = host.diagnose(HingealignInput(1, 0, stamp))
        val failed = host.diagnose(HingealignInput(-1, 300, stamp))
        val ready = host.diagnose(HingealignInput(1, 300, stamp))
        assertEquals("hinge.align.width_zero", host.reasonOf(empty))
        assertEquals("hinge.align.negative", host.reasonOf(failed))
        assertEquals("hinge.align.ok_title", host.reasonOf(ready))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val empty = host.diagnose(HingealignInput(1, 0, stamp))
        val degraded = host.diagnose(HingealignInput(3, 300, stamp))
        assertEquals("hinge.align.sug_set_width", host.suggestionOf(empty))
        assertEquals("hinge.align.sug_press_again", host.suggestionOf(degraded))
    }

    @Test
    fun snapshotMsEchoesStampForEveryState() {
        val empty = host.diagnose(HingealignInput(1, 0, stamp))
        val failed = host.diagnose(HingealignInput(-1, 300, stamp))
        val degraded = host.diagnose(HingealignInput(3, 300, stamp))
        val ready = host.diagnose(HingealignInput(1, 300, stamp))
        assertEquals(stamp, host.snapshotMs(empty))
        assertEquals(stamp, host.snapshotMs(failed))
        assertEquals(stamp, host.snapshotMs(degraded))
        assertEquals(stamp, host.snapshotMs(ready))
    }

    @Test
    fun readyHasNoActionButOthersDo() {
        val ready = host.diagnose(HingealignInput(1, 300, stamp))
        val empty = host.diagnose(HingealignInput(1, 0, stamp))
        val failed = host.diagnose(HingealignInput(-1, 300, stamp))
        val degraded = host.diagnose(HingealignInput(3, 300, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
        assertTrue(host.hasAction(degraded))
    }

    @Test
    fun statsOfCountsEachStateOnce() {
        val ready = HingealignStats.of(host.diagnose(HingealignInput(1, 300, stamp)))
        val empty = HingealignStats.of(host.diagnose(HingealignInput(1, 0, stamp)))
        val failed = HingealignStats.of(host.diagnose(HingealignInput(-1, 300, stamp)))
        val degraded = HingealignStats.of(host.diagnose(HingealignInput(3, 300, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        assertEquals(1, degraded.degradedCount)
    }

    @Test
    fun statsMergeSumsAllCounters() {
        val a = HingealignStats(readyCount = 2, emptyCount = 1)
        val b = HingealignStats(degradedCount = 1, failedCount = 1)
        val m = HingealignStats.merge(a, b)
        assertEquals(5, m.total)
        assertEquals(2, m.readyCount)
        assertEquals(1, m.degradedCount)
        assertEquals(1, m.emptyCount)
        assertEquals(1, m.failedCount)
    }

    // 对账 · 状态名回查：四态各自映射到固定状态串。
    @Test
    fun stateOfMapsEachState() {
        assertEquals("Ready", HingealignStats.stateOf(host.diagnose(HingealignInput(1, 300, stamp))))
        assertEquals("Degraded", HingealignStats.stateOf(host.diagnose(HingealignInput(3, 300, stamp))))
        assertEquals("Empty", HingealignStats.stateOf(host.diagnose(HingealignInput(1, 0, stamp))))
        assertEquals("Failed", HingealignStats.stateOf(host.diagnose(HingealignInput(-1, 300, stamp))))
    }

    // 对账 · 单态统计总数为一。
    @Test
    fun singleStateStatsTotalOne() {
        val s = HingealignStats.of(host.diagnose(HingealignInput(1, 300, stamp)))
        assertEquals(1, s.total)
    }
}
