package io.legado.app.core.host.bmkdrag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BmkdragHost 与指示线几何的行为契约，全部断言具体数值。
 */
class BmkdragHostTest {

    private val host = BmkdragHost()

    @Test
    fun singleItemListIsEmptyState() {
        val r = host.drop(BmkdragInput(0, 0, 1))
        assertTrue(r is BmkdragResult.Empty)
        assertEquals("bmk.drag.too_few", (r as BmkdragResult.Empty).reasonKey)
    }

    @Test
    fun zeroSizeIsEmptyState() {
        assertTrue(host.drop(BmkdragInput(0, 0, 0)) is BmkdragResult.Empty)
    }

    @Test
    fun forwardMoveGivesShiftedRange() {
        val r = host.drop(BmkdragInput(1, 4, 6)) as BmkdragResult.Ready
        assertEquals(4, r.insertAt)
        assertEquals(1, r.shiftedFrom)
        assertEquals(4, r.shiftedTo)
        assertFalse(r.noop)
    }

    @Test
    fun backwardMoveGivesShiftedRange() {
        val r = host.drop(BmkdragInput(5, 2, 7)) as BmkdragResult.Ready
        assertEquals(2, r.insertAt)
        assertEquals(2, r.shiftedFrom)
        assertEquals(5, r.shiftedTo)
    }

    @Test
    fun sameIndexIsNoop() {
        val r = host.drop(BmkdragInput(3, 3, 5)) as BmkdragResult.Ready
        assertTrue(r.noop)
        assertEquals(1, BmkdragStats.of(r).noopCount)
    }

    @Test
    fun fromOutOfRangeFails() {
        val r = host.drop(BmkdragInput(9, 1, 5))
        assertTrue(r is BmkdragResult.Failed)
        assertEquals(1, (r as BmkdragResult.Failed).code)
    }

    @Test
    fun negativeFromFails() {
        assertTrue(host.drop(BmkdragInput(-1, 0, 5)) is BmkdragResult.Failed)
    }

    @Test
    fun toBeyondEndIsClamped() {
        val r = host.drop(BmkdragInput(0, 9, 5)) as BmkdragResult.Degraded
        assertEquals(4, r.insertAt)
        assertEquals(5, r.clampedBy)
    }

    @Test
    fun negativeToIsClampedToZero() {
        val r = host.drop(BmkdragInput(2, -3, 5)) as BmkdragResult.Degraded
        assertEquals(0, r.insertAt)
        assertEquals(3, r.clampedBy)
    }

    @Test
    fun applyMovesItemToTargetIndex() {
        val order = listOf(10, 20, 30, 40)
        assertEquals(listOf(20, 30, 10, 40), host.apply(order, 0, 2))
        assertEquals(listOf(10, 20, 30, 40), host.apply(order, 2, 2))
        assertEquals(order, host.apply(order, 0, 9))
        assertTrue(host.apply(emptyList(), 0, 1).isEmpty())
    }

    @Test
    fun swapExchangesNeighbours() {
        assertEquals(listOf(2, 1, 3), host.swap(listOf(1, 2, 3), 0))
        assertEquals(listOf(1, 2, 3), host.swap(listOf(1, 2, 3), 2))
    }

    @Test
    fun indicatorInsideViewportNeedsNoScroll() {
        val g = host.indicator(gapIndex = 2, itemHeight = 40, topOffset = 0, viewportHeight = 400, size = 10)
        assertEquals(2, g.gapIndex)
        assertEquals(80, g.lineY)
        assertFalse(g.needScroll)
        assertEquals(0, g.scrollBy)
    }

    @Test
    fun indicatorBelowViewportScrollsDown() {
        val g = host.indicator(gapIndex = 9, itemHeight = 40, topOffset = 0, viewportHeight = 300, size = 10)
        assertTrue(g.needScroll)
        assertEquals(100, g.scrollBy)
    }

    @Test
    fun indicatorAboveViewportScrollsUp() {
        val g = host.indicator(gapIndex = 0, itemHeight = 40, topOffset = -120, viewportHeight = 300, size = 10)
        assertTrue(g.needScroll)
        assertEquals(-160, g.scrollBy)
    }
}
