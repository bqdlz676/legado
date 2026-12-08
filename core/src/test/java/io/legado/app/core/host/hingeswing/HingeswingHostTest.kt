package io.legado.app.core.host.hingeswing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻页轴位移契约：首尾位移、撕页判定与建议角逐项断言，覆盖正例、边界与非法输入。
 */
class HingeswingHostTest {

    private val host = HingeswingHost()
    private val stamp = 1733548800000L

    @Test
    fun negativeAngleFails() {
        val r = host.diagnose(HingeswingInput(-1, 100, stamp))
        assertTrue(r is HingeswingResult.Failed)
        assertEquals(1, (r as HingeswingResult.Failed).code)
        assertEquals("hinge.swing.negative", r.reasonKey)
    }

    @Test
    fun negativeSpineLengthFails() {
        val r = host.diagnose(HingeswingInput(90, -2, stamp))
        assertTrue(r is HingeswingResult.Failed)
        assertEquals(1, (r as HingeswingResult.Failed).code)
        assertEquals("hinge.swing.sug_check_input", r.suggestionKey)
    }

    @Test
    fun angleAboveFullFails() {
        val r = host.diagnose(HingeswingInput(181, 100, stamp))
        assertTrue(r is HingeswingResult.Failed)
        val f = r as HingeswingResult.Failed
        assertEquals(2, f.code)
        assertEquals("hinge.swing.angle_illegal", f.reasonKey)
        assertEquals("hinge.swing.sug_pick_angle", f.suggestionKey)
    }

    @Test
    fun zeroSpineIsEmpty() {
        val r = host.diagnose(HingeswingInput(90, 0, stamp))
        assertTrue(r is HingeswingResult.Empty)
        val e = r as HingeswingResult.Empty
        assertEquals("hinge.swing.spine_zero", e.reasonKey)
        assertEquals("hinge.swing.sug_set_spine", e.suggestionKey)
    }

    @Test
    fun rightAngleTearsWithSuggestedFortyFive() {
        val r = host.diagnose(HingeswingInput(90, 100, stamp))
        assertTrue(r is HingeswingResult.Degraded)
        val d = r as HingeswingResult.Degraded
        assertEquals(50, d.displacement)
        assertEquals(25, d.quarter)
        assertEquals(45, d.suggestedAngle)
        assertEquals("hinge.swing.tear_risk", d.reasonKey)
        assertEquals("hinge.swing.sug_reduce_angle", d.suggestionKey)
    }

    @Test
    fun boundaryQuarterDisplacementIsReady() {
        val r = host.diagnose(HingeswingInput(45, 100, stamp))
        assertTrue(r is HingeswingResult.Ready)
        val ready = r as HingeswingResult.Ready
        assertEquals(25, ready.displacement)
        assertEquals(25, ready.quarter)
        assertEquals(45, ready.suggestedAngle)
        assertEquals("hinge.swing.sug_none", ready.suggestionKey)
    }

    @Test
    fun belowQuarterDisplacementIsReady() {
        val r = host.diagnose(HingeswingInput(44, 100, stamp))
        assertTrue(r is HingeswingResult.Ready)
        val ready = r as HingeswingResult.Ready
        assertEquals(24, ready.displacement)
        assertEquals(44, ready.suggestedAngle)
    }

    @Test
    fun shortSpineStillTearsAtRightAngle() {
        val r = host.diagnose(HingeswingInput(90, 40, stamp))
        assertTrue(r is HingeswingResult.Degraded)
        val d = r as HingeswingResult.Degraded
        assertEquals(20, d.displacement)
        assertEquals(10, d.quarter)
        assertEquals(45, d.suggestedAngle)
    }

    @Test
    fun zeroAngleHasZeroDisplacementReady() {
        val r = host.diagnose(HingeswingInput(0, 100, stamp))
        assertTrue(r is HingeswingResult.Ready)
        val ready = r as HingeswingResult.Ready
        assertEquals(0, ready.displacement)
        assertEquals(0, ready.suggestedAngle)
    }

    @Test
    fun fullAngleTears() {
        val r = host.diagnose(HingeswingInput(180, 100, stamp))
        assertTrue(r is HingeswingResult.Degraded)
        val d = r as HingeswingResult.Degraded
        assertEquals(100, d.displacement)
        assertEquals(45, d.suggestedAngle)
    }

    @Test
    fun tinySpineSuggestedAngleComputed() {
        val r = host.diagnose(HingeswingInput(90, 10, stamp))
        assertTrue(r is HingeswingResult.Degraded)
        val d = r as HingeswingResult.Degraded
        assertEquals(5, d.displacement)
        assertEquals(2, d.quarter)
        assertEquals(36, d.suggestedAngle)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val empty = host.diagnose(HingeswingInput(90, 0, stamp))
        val failed = host.diagnose(HingeswingInput(181, 100, stamp))
        val ready = host.diagnose(HingeswingInput(45, 100, stamp))
        assertEquals("hinge.swing.spine_zero", host.reasonOf(empty))
        assertEquals("hinge.swing.angle_illegal", host.reasonOf(failed))
        assertEquals("hinge.swing.ok_title", host.reasonOf(ready))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val empty = host.diagnose(HingeswingInput(90, 0, stamp))
        val degraded = host.diagnose(HingeswingInput(90, 100, stamp))
        assertEquals("hinge.swing.sug_set_spine", host.suggestionOf(empty))
        assertEquals("hinge.swing.sug_reduce_angle", host.suggestionOf(degraded))
    }

    @Test
    fun snapshotMsEchoesStampForEveryState() {
        val empty = host.diagnose(HingeswingInput(90, 0, stamp))
        val failed = host.diagnose(HingeswingInput(181, 100, stamp))
        val degraded = host.diagnose(HingeswingInput(90, 100, stamp))
        val ready = host.diagnose(HingeswingInput(45, 100, stamp))
        assertEquals(stamp, host.snapshotMs(empty))
        assertEquals(stamp, host.snapshotMs(failed))
        assertEquals(stamp, host.snapshotMs(degraded))
        assertEquals(stamp, host.snapshotMs(ready))
    }

    @Test
    fun readyHasNoActionButOthersDo() {
        val ready = host.diagnose(HingeswingInput(45, 100, stamp))
        val empty = host.diagnose(HingeswingInput(90, 0, stamp))
        val failed = host.diagnose(HingeswingInput(181, 100, stamp))
        val degraded = host.diagnose(HingeswingInput(90, 100, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
        assertTrue(host.hasAction(degraded))
    }

    @Test
    fun statsOfCountsEachStateOnce() {
        val ready = HingeswingStats.of(host.diagnose(HingeswingInput(45, 100, stamp)))
        val empty = HingeswingStats.of(host.diagnose(HingeswingInput(90, 0, stamp)))
        val failed = HingeswingStats.of(host.diagnose(HingeswingInput(181, 100, stamp)))
        val degraded = HingeswingStats.of(host.diagnose(HingeswingInput(90, 100, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        assertEquals(1, degraded.degradedCount)
    }

    @Test
    fun statsMergeSumsAllCounters() {
        val a = HingeswingStats(readyCount = 2, emptyCount = 1)
        val b = HingeswingStats(degradedCount = 1, failedCount = 1)
        val m = HingeswingStats.merge(a, b)
        assertEquals(5, m.total)
        assertEquals(2, m.readyCount)
        assertEquals(1, m.degradedCount)
        assertEquals(1, m.emptyCount)
        assertEquals(1, m.failedCount)
    }

    // 对账 · 状态名回查：四态各自映射到固定状态串。
    @Test
    fun stateOfMapsEachState() {
        assertEquals("Ready", HingeswingStats.stateOf(host.diagnose(HingeswingInput(45, 100, stamp))))
        assertEquals("Degraded", HingeswingStats.stateOf(host.diagnose(HingeswingInput(90, 100, stamp))))
        assertEquals("Empty", HingeswingStats.stateOf(host.diagnose(HingeswingInput(90, 0, stamp))))
        assertEquals("Failed", HingeswingStats.stateOf(host.diagnose(HingeswingInput(181, 100, stamp))))
    }

    // 对账 · 单态统计总数为一。
    @Test
    fun singleStateStatsTotalOne() {
        val s = HingeswingStats.of(host.diagnose(HingeswingInput(45, 100, stamp)))
        assertEquals(1, s.total)
    }
}
