package io.legado.app.core.host.slipcaseblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 函套空态契约：三种空态文案键、建议键与超抽/非法边界，逐项断言数值与键。
 */
class SlipcaseblankHostTest {

    private val host = SlipcaseblankHost()

    @Test
    fun negativeThicknessFails() {
        val r = host.resolve(SlipcaseblankInput(-1, 210, 310, 50, 0L))
        assertTrue(r is SlipcaseblankResult.Failed)
        assertEquals(1, (r as SlipcaseblankResult.Failed).code)
        assertEquals("slipcase.blank.illegal_measure", r.reasonKey)
    }

    @Test
    fun negativeDrawnDistanceFails() {
        val r = host.resolve(SlipcaseblankInput(100, 210, 310, -1, 0L))
        assertTrue(r is SlipcaseblankResult.Failed)
        assertEquals(1, (r as SlipcaseblankResult.Failed).code)
    }

    @Test
    fun negativeCavityFails() {
        val r = host.resolve(SlipcaseblankInput(100, -1, 310, 50, 0L))
        assertTrue(r is SlipcaseblankResult.Failed)
        assertEquals(2, (r as SlipcaseblankResult.Failed).code)
        assertEquals("slipcase.blank.illegal_cavity", r.reasonKey)
    }

    @Test
    fun zeroCavityLengthIsBadCavityEmpty() {
        val r = host.resolve(SlipcaseblankInput(100, 0, 310, 50, 0L))
        assertTrue(r is SlipcaseblankResult.Empty)
        val e = r as SlipcaseblankResult.Empty
        assertEquals("slipcase.blank.bad_cavity", e.reasonKey)
        assertEquals("slipcase.blank.suggest_check_cavity", e.suggestionKey)
    }

    @Test
    fun zeroCavityHeightIsBadCavityEmpty() {
        val r = host.resolve(SlipcaseblankInput(100, 210, 0, 50, 0L))
        assertTrue(r is SlipcaseblankResult.Empty)
        assertEquals("slipcase.blank.bad_cavity", (r as SlipcaseblankResult.Empty).reasonKey)
    }

    @Test
    fun zeroThicknessIsEmptyShelf() {
        val r = host.resolve(SlipcaseblankInput(0, 210, 310, 0, 0L))
        assertTrue(r is SlipcaseblankResult.Empty)
        val e = r as SlipcaseblankResult.Empty
        assertEquals("slipcase.blank.empty_shelf", e.reasonKey)
        assertEquals("slipcase.blank.suggest_add_book", e.suggestionKey)
    }

    @Test
    fun zeroDrawnDistanceIsNoDrawEmpty() {
        val r = host.resolve(SlipcaseblankInput(100, 210, 310, 0, 0L))
        assertTrue(r is SlipcaseblankResult.Empty)
        val e = r as SlipcaseblankResult.Empty
        assertEquals("slipcase.blank.no_draw", e.reasonKey)
        assertEquals("slipcase.blank.suggest_pull_out", e.suggestionKey)
    }

    @Test
    fun overdrawnIsDegradedPushBack() {
        val r = host.resolve(SlipcaseblankInput(100, 210, 310, 120, 0L))
        assertTrue(r is SlipcaseblankResult.Degraded)
        val d = r as SlipcaseblankResult.Degraded
        assertEquals("slipcase.blank.overdrawn", d.reasonKey)
        assertEquals("slipcase.blank.suggest_push_back", d.suggestionKey)
    }

    @Test
    fun activeInputReturnsReady() {
        val r = host.resolve(SlipcaseblankInput(100, 210, 310, 50, 0L))
        assertTrue(r is SlipcaseblankResult.Ready)
        val d = r as SlipcaseblankResult.Ready
        assertEquals("slipcase.blank.active", d.activeKey)
        assertEquals("slipcase.blank.suggest_none", d.suggestionKey)
    }

    @Test
    fun cavityIllegalChecksBothAxes() {
        assertTrue(host.cavityIllegal(0, 310))
        assertTrue(host.cavityIllegal(210, 0))
        assertTrue(host.cavityIllegal(-1, 310))
        assertFalse(host.cavityIllegal(210, 310))
    }

    @Test
    fun shelfEmptyOnlyAtZero() {
        assertTrue(host.shelfEmpty(0))
        assertFalse(host.shelfEmpty(100))
        assertFalse(host.shelfEmpty(-1))
    }

    @Test
    fun notDrawnOnlyAtZero() {
        assertTrue(host.notDrawn(0))
        assertFalse(host.notDrawn(50))
        assertFalse(host.notDrawn(-1))
    }

    @Test
    fun reasonKeyOfMatchesResolveState() {
        assertEquals("slipcase.blank.active", host.reasonKeyOf(SlipcaseblankInput(100, 210, 310, 50, 0L)))
        assertEquals("slipcase.blank.no_draw", host.reasonKeyOf(SlipcaseblankInput(100, 210, 310, 0, 0L)))
        assertEquals("slipcase.blank.empty_shelf", host.reasonKeyOf(SlipcaseblankInput(0, 210, 310, 0, 0L)))
        assertEquals("slipcase.blank.overdrawn", host.reasonKeyOf(SlipcaseblankInput(100, 210, 310, 120, 0L)))
    }

    @Test
    fun suggestionKeyOfPairsWithState() {
        assertEquals("slipcase.blank.suggest_none", host.suggestionKeyOf(SlipcaseblankInput(100, 210, 310, 50, 0L)))
        assertEquals("slipcase.blank.suggest_pull_out", host.suggestionKeyOf(SlipcaseblankInput(100, 210, 310, 0, 0L)))
        assertEquals("slipcase.blank.suggest_check_input", host.suggestionKeyOf(SlipcaseblankInput(-1, 210, 310, 50, 0L)))
    }

    @Test
    fun statsSplitThreeEmptyReasons() {
        val shelf = SlipcaseblankStats.of(host.resolve(SlipcaseblankInput(0, 210, 310, 0, 0L)))
        assertEquals(1, shelf.emptyCount)
        assertEquals(1, shelf.emptyShelfCount)
        val cavity = SlipcaseblankStats.of(host.resolve(SlipcaseblankInput(100, 0, 310, 50, 0L)))
        assertEquals(1, cavity.badCavityCount)
        val draw = SlipcaseblankStats.of(host.resolve(SlipcaseblankInput(100, 210, 310, 0, 0L)))
        assertEquals(1, draw.noDrawCount)
    }

    @Test
    fun statsMergeSumsEmptyReasons() {
        val a = SlipcaseblankStats(emptyCount = 1, emptyShelfCount = 1)
        val b = SlipcaseblankStats(emptyCount = 1, noDrawCount = 1)
        val m = SlipcaseblankStats.merge(a, b)
        assertEquals(2, m.total)
        assertEquals(2, m.emptyCount)
        assertEquals(1, m.emptyShelfCount)
        assertEquals(1, m.noDrawCount)
    }

    @Test
    fun stateOfMapsFourStates() {
        val ready = host.resolve(SlipcaseblankInput(100, 210, 310, 50, 0L))
        val degraded = host.resolve(SlipcaseblankInput(100, 210, 310, 120, 0L))
        val empty = host.resolve(SlipcaseblankInput(0, 210, 310, 0, 0L))
        val failed = host.resolve(SlipcaseblankInput(-1, 210, 310, 50, 0L))
        assertEquals("Ready", SlipcaseblankStats.stateOf(ready))
        assertEquals("Degraded", SlipcaseblankStats.stateOf(degraded))
        assertEquals("Empty", SlipcaseblankStats.stateOf(empty))
        assertEquals("Failed", SlipcaseblankStats.stateOf(failed))
    }
}
