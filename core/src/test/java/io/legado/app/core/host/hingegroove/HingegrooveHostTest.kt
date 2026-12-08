package io.legado.app.core.host.hingegroove

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压槽折角契约：角度、加深判定与建议槽深逐项断言，覆盖正例、边界与非法输入。
 */
class HingegrooveHostTest {

    private val host = HingegrooveHost()
    private val stamp = 1733548800000L

    @Test
    fun negativeGrooveDepthFails() {
        val r = host.diagnose(HingegrooveInput(-1, 8, stamp))
        assertTrue(r is HingegrooveResult.Failed)
        assertEquals(1, (r as HingegrooveResult.Failed).code)
        assertEquals("hinge.groove.negative", r.reasonKey)
    }

    @Test
    fun negativeCoverThicknessFails() {
        val r = host.diagnose(HingegrooveInput(12, -2, stamp))
        assertTrue(r is HingegrooveResult.Failed)
        assertEquals(1, (r as HingegrooveResult.Failed).code)
        assertEquals("hinge.groove.sug_check_input", r.suggestionKey)
    }

    @Test
    fun zeroCoverThicknessIllegalFails() {
        val r = host.diagnose(HingegrooveInput(12, 0, stamp))
        assertTrue(r is HingegrooveResult.Failed)
        val f = r as HingegrooveResult.Failed
        assertEquals(2, f.code)
        assertEquals("hinge.groove.cover_illegal", f.reasonKey)
        assertEquals("hinge.groove.sug_pick_cover", f.suggestionKey)
    }

    @Test
    fun zeroGrooveDepthIsEmpty() {
        val r = host.diagnose(HingegrooveInput(0, 8, stamp))
        assertTrue(r is HingegrooveResult.Empty)
        val e = r as HingegrooveResult.Empty
        assertEquals("hinge.groove.groove_zero", e.reasonKey)
        assertEquals("hinge.groove.sug_cut_groove", e.suggestionKey)
    }

    @Test
    fun readyCaseComputesAngleOneHundred() {
        val r = host.diagnose(HingegrooveInput(12, 8, stamp))
        assertTrue(r is HingegrooveResult.Ready)
        val ready = r as HingegrooveResult.Ready
        assertEquals(100, ready.angle)
        assertFalse(ready.needDeepen)
        assertEquals(12, ready.suggestedDepth)
        assertEquals("hinge.groove.ok_title", ready.titleKey)
        assertEquals("hinge.groove.sug_none", ready.suggestionKey)
    }

    @Test
    fun boundaryDepthEqualsCoverIsReadyAtSixty() {
        val r = host.diagnose(HingegrooveInput(10, 10, stamp))
        assertTrue(r is HingegrooveResult.Ready)
        val ready = r as HingegrooveResult.Ready
        assertEquals(60, ready.angle)
        assertEquals(10, ready.suggestedDepth)
    }

    @Test
    fun shallowGrooveDegradesWithSuggestedDepth() {
        val r = host.diagnose(HingegrooveInput(9, 10, stamp))
        assertTrue(r is HingegrooveResult.Degraded)
        val d = r as HingegrooveResult.Degraded
        assertEquals(47, d.angle)
        assertEquals(10, d.suggestedDepth)
        assertEquals("hinge.groove.too_shallow", d.reasonKey)
        assertEquals("hinge.groove.sug_deepen", d.suggestionKey)
    }

    @Test
    fun deepShallowClampsAngleToZero() {
        val r = host.diagnose(HingegrooveInput(10, 15, stamp))
        assertTrue(r is HingegrooveResult.Degraded)
        val d = r as HingegrooveResult.Degraded
        assertEquals(0, d.angle)
        assertEquals(15, d.suggestedDepth)
    }

    @Test
    fun veryThickCoverClampsToZero() {
        val r = host.diagnose(HingegrooveInput(6, 10, stamp))
        assertTrue(r is HingegrooveResult.Degraded)
        val d = r as HingegrooveResult.Degraded
        assertEquals(0, d.angle)
        assertEquals(10, d.suggestedDepth)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val empty = host.diagnose(HingegrooveInput(0, 8, stamp))
        val failed = host.diagnose(HingegrooveInput(12, 0, stamp))
        val ready = host.diagnose(HingegrooveInput(12, 8, stamp))
        assertEquals("hinge.groove.groove_zero", host.reasonOf(empty))
        assertEquals("hinge.groove.cover_illegal", host.reasonOf(failed))
        assertEquals("hinge.groove.ok_title", host.reasonOf(ready))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val empty = host.diagnose(HingegrooveInput(0, 8, stamp))
        val degraded = host.diagnose(HingegrooveInput(9, 10, stamp))
        assertEquals("hinge.groove.sug_cut_groove", host.suggestionOf(empty))
        assertEquals("hinge.groove.sug_deepen", host.suggestionOf(degraded))
    }

    @Test
    fun snapshotMsEchoesStampForEveryState() {
        val empty = host.diagnose(HingegrooveInput(0, 8, stamp))
        val failed = host.diagnose(HingegrooveInput(12, 0, stamp))
        val degraded = host.diagnose(HingegrooveInput(9, 10, stamp))
        val ready = host.diagnose(HingegrooveInput(12, 8, stamp))
        assertEquals(stamp, host.snapshotMs(empty))
        assertEquals(stamp, host.snapshotMs(failed))
        assertEquals(stamp, host.snapshotMs(degraded))
        assertEquals(stamp, host.snapshotMs(ready))
    }

    @Test
    fun readyHasNoActionButOthersDo() {
        val ready = host.diagnose(HingegrooveInput(12, 8, stamp))
        val empty = host.diagnose(HingegrooveInput(0, 8, stamp))
        val failed = host.diagnose(HingegrooveInput(12, 0, stamp))
        val degraded = host.diagnose(HingegrooveInput(9, 10, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
        assertTrue(host.hasAction(degraded))
    }

    @Test
    fun statsOfCountsEachStateOnce() {
        val ready = HingegrooveStats.of(host.diagnose(HingegrooveInput(12, 8, stamp)))
        val empty = HingegrooveStats.of(host.diagnose(HingegrooveInput(0, 8, stamp)))
        val failed = HingegrooveStats.of(host.diagnose(HingegrooveInput(12, 0, stamp)))
        val degraded = HingegrooveStats.of(host.diagnose(HingegrooveInput(9, 10, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        assertEquals(1, degraded.degradedCount)
    }

    @Test
    fun statsMergeSumsAllCounters() {
        val a = HingegrooveStats(readyCount = 2, emptyCount = 1)
        val b = HingegrooveStats(degradedCount = 1, failedCount = 1)
        val m = HingegrooveStats.merge(a, b)
        assertEquals(5, m.total)
        assertEquals(2, m.readyCount)
        assertEquals(1, m.degradedCount)
        assertEquals(1, m.emptyCount)
        assertEquals(1, m.failedCount)
    }

    @Test
    fun readySuggestedDepthKeepsGrooveDepth() {
        val ready = host.diagnose(HingegrooveInput(20, 8, stamp)) as HingegrooveResult.Ready
        assertEquals(20, ready.suggestedDepth)
        assertEquals(132, ready.angle)
    }

    // 对账 · 状态名回查：四态各自映射到固定状态串。
    @Test
    fun stateOfMapsEachState() {
        assertEquals("Ready", HingegrooveStats.stateOf(host.diagnose(HingegrooveInput(12, 8, stamp))))
        assertEquals("Degraded", HingegrooveStats.stateOf(host.diagnose(HingegrooveInput(9, 10, stamp))))
        assertEquals("Empty", HingegrooveStats.stateOf(host.diagnose(HingegrooveInput(0, 8, stamp))))
        assertEquals("Failed", HingegrooveStats.stateOf(host.diagnose(HingegrooveInput(12, 0, stamp))))
    }

    // 对账 · 单态统计总数为一。
    @Test
    fun singleStateStatsTotalOne() {
        val s = HingegrooveStats.of(host.diagnose(HingegrooveInput(12, 8, stamp)))
        assertEquals(1, s.total)
    }
}
