package io.legado.app.core.host.jacketwrap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 护封套合契约：展开总宽、四边包边宽、接长判定与空态文案键，逐项断言具体值。
 */
class JacketwrapHostTest {

    private val host = JacketwrapHost()
    private val stamp = 1733548800000L

    @Test
    fun readyComputesUnfoldTotalAndFourEdges() {
        val r = host.diagnose(JacketwrapInput(150, 220, 30, stamp))
        assertTrue(r is JacketwrapResult.Ready)
        val ready = r as JacketwrapResult.Ready
        assertEquals(330, ready.unfoldTotal)
        assertEquals(95, ready.topEdge)
        assertEquals(95, ready.bottomEdge)
        assertEquals(60, ready.leftEdge)
        assertEquals(60, ready.rightEdge)
        assertEquals(60, ready.edgeWrap)
    }

    @Test
    fun unfoldTotalIsTwiceCoverWidthPlusThickness() {
        val r = host.diagnose(JacketwrapInput(120, 200, 18, stamp))
        val ready = r as JacketwrapResult.Ready
        assertEquals(120 * 2 + 18, ready.unfoldTotal)
        assertEquals(258, ready.unfoldTotal)
    }

    @Test
    fun topBottomSplitLeavesRemainderOnBottom() {
        val r = host.diagnose(JacketwrapInput(150, 221, 30, stamp))
        val ready = r as JacketwrapResult.Ready
        assertEquals(95, ready.topEdge)
        assertEquals(96, ready.bottomEdge)
    }

    @Test
    fun leftRightSplitLeavesRemainderOnRight() {
        val r = host.diagnose(JacketwrapInput(151, 220, 30, stamp))
        val ready = r as JacketwrapResult.Ready
        assertEquals(60, ready.leftEdge)
        assertEquals(61, ready.rightEdge)
    }

    @Test
    fun edgeWrapIsMinimumOfFourEdges() {
        val r = host.diagnose(JacketwrapInput(150, 205, 30, stamp))
        val ready = r as JacketwrapResult.Ready
        assertEquals(87, ready.topEdge)
        assertEquals(88, ready.bottomEdge)
        assertEquals(60, ready.leftEdge)
        assertEquals(60, ready.rightEdge)
        assertEquals(60, ready.edgeWrap)
    }

    @Test
    fun wrapExactlyTenStaysReady() {
        val r = host.diagnose(JacketwrapInput(40, 40, 20, stamp))
        assertTrue(r is JacketwrapResult.Ready)
        assertEquals(10, (r as JacketwrapResult.Ready).edgeWrap)
    }

    @Test
    fun wrapBelowTenDegradesWithSuggestedSide() {
        val r = host.diagnose(JacketwrapInput(39, 39, 20, stamp))
        assertTrue(r is JacketwrapResult.Degraded)
        val degraded = r as JacketwrapResult.Degraded
        assertEquals(98, degraded.unfoldTotal)
        assertEquals(9, degraded.edgeWrap)
        assertEquals(10, degraded.suggestedSide)
        assertEquals("jacket.wrap.edge_short", degraded.reasonKey)
        assertEquals("jacket.wrap.sug_lengthen", degraded.suggestionKey)
    }

    @Test
    fun zeroThicknessIsValidReady() {
        val r = host.diagnose(JacketwrapInput(150, 200, 0, stamp))
        assertTrue(r is JacketwrapResult.Ready)
        val ready = r as JacketwrapResult.Ready
        assertEquals(300, ready.unfoldTotal)
        assertEquals(100, ready.topEdge)
        assertEquals(100, ready.bottomEdge)
        assertEquals(75, ready.leftEdge)
        assertEquals(75, ready.rightEdge)
    }

    @Test
    fun zeroCoverWidthIsEmptyWithAddWidthSuggestion() {
        val r = host.diagnose(JacketwrapInput(0, 200, 20, stamp))
        assertTrue(r is JacketwrapResult.Empty)
        val empty = r as JacketwrapResult.Empty
        assertEquals("jacket.wrap.width_zero", empty.reasonKey)
        assertEquals("jacket.wrap.sug_add_width", empty.suggestionKey)
    }

    @Test
    fun zeroCoverHeightIsEmptyWithAddHeightSuggestion() {
        val r = host.diagnose(JacketwrapInput(150, 0, 20, stamp))
        assertTrue(r is JacketwrapResult.Empty)
        val empty = r as JacketwrapResult.Empty
        assertEquals("jacket.wrap.height_zero", empty.reasonKey)
        assertEquals("jacket.wrap.sug_add_height", empty.suggestionKey)
    }

    @Test
    fun negativeCoverWidthFailsWithCheckInput() {
        val r = host.diagnose(JacketwrapInput(-1, 200, 20, stamp))
        assertTrue(r is JacketwrapResult.Failed)
        val failed = r as JacketwrapResult.Failed
        assertEquals(1, failed.code)
        assertEquals("jacket.wrap.negative", failed.reasonKey)
        assertEquals("jacket.wrap.sug_check_input", failed.suggestionKey)
    }

    @Test
    fun negativeCoverHeightFailsWithCheckInput() {
        val r = host.diagnose(JacketwrapInput(150, -2, 20, stamp))
        assertTrue(r is JacketwrapResult.Failed)
        assertEquals(1, (r as JacketwrapResult.Failed).code)
    }

    @Test
    fun negativeThicknessFailsWithCheckInput() {
        val r = host.diagnose(JacketwrapInput(150, 200, -3, stamp))
        assertTrue(r is JacketwrapResult.Failed)
        assertEquals(1, (r as JacketwrapResult.Failed).code)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val ready = host.diagnose(JacketwrapInput(150, 220, 30, stamp))
        val degraded = host.diagnose(JacketwrapInput(39, 39, 20, stamp))
        val empty = host.diagnose(JacketwrapInput(0, 200, 20, stamp))
        val failed = host.diagnose(JacketwrapInput(-1, 200, 20, stamp))
        assertEquals("jacket.wrap.ok_title", host.reasonOf(ready))
        assertEquals("jacket.wrap.edge_short", host.reasonOf(degraded))
        assertEquals("jacket.wrap.width_zero", host.reasonOf(empty))
        assertEquals("jacket.wrap.negative", host.reasonOf(failed))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val ready = host.diagnose(JacketwrapInput(150, 220, 30, stamp))
        val degraded = host.diagnose(JacketwrapInput(39, 39, 20, stamp))
        val empty = host.diagnose(JacketwrapInput(150, 0, 20, stamp))
        val failed = host.diagnose(JacketwrapInput(-1, 200, 20, stamp))
        assertEquals("jacket.wrap.sug_none", host.suggestionOf(ready))
        assertEquals("jacket.wrap.sug_lengthen", host.suggestionOf(degraded))
        assertEquals("jacket.wrap.sug_add_height", host.suggestionOf(empty))
        assertEquals("jacket.wrap.sug_check_input", host.suggestionOf(failed))
    }

    @Test
    fun readyHasNoActionButOtherStatesDo() {
        val ready = host.diagnose(JacketwrapInput(150, 220, 30, stamp))
        val degraded = host.diagnose(JacketwrapInput(39, 39, 20, stamp))
        val empty = host.diagnose(JacketwrapInput(0, 200, 20, stamp))
        val failed = host.diagnose(JacketwrapInput(-1, 200, 20, stamp))
        assertFalse(host.hasAction(ready))
        assertTrue(host.hasAction(degraded))
        assertTrue(host.hasAction(empty))
        assertTrue(host.hasAction(failed))
    }

    @Test
    fun statsOfAndMergeSumCounters() {
        val ready = JacketwrapStats.of(host.diagnose(JacketwrapInput(150, 220, 30, stamp)))
        val degraded = JacketwrapStats.of(host.diagnose(JacketwrapInput(39, 39, 20, stamp)))
        val empty = JacketwrapStats.of(host.diagnose(JacketwrapInput(0, 200, 20, stamp)))
        val failed = JacketwrapStats.of(host.diagnose(JacketwrapInput(-1, 200, 20, stamp)))
        assertEquals(1, ready.readyCount)
        assertEquals(1, degraded.degradedCount)
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
        val merged = JacketwrapStats.merge(ready, JacketwrapStats(degradedCount = 2))
        assertEquals(3, merged.total)
        assertEquals(1, merged.readyCount)
        assertEquals(2, merged.degradedCount)
    }

    @Test
    fun snapshotMsEchoesStampForEveryState() {
        val ready = host.diagnose(JacketwrapInput(150, 220, 30, stamp))
        val degraded = host.diagnose(JacketwrapInput(39, 39, 20, stamp))
        val empty = host.diagnose(JacketwrapInput(0, 200, 20, stamp))
        val failed = host.diagnose(JacketwrapInput(-1, 200, 20, stamp))
        assertEquals(stamp, host.snapshotMs(ready))
        assertEquals(stamp, host.snapshotMs(degraded))
        assertEquals(stamp, host.snapshotMs(empty))
        assertEquals(stamp, host.snapshotMs(failed))
    }
}
