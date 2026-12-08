package io.legado.app.core.host.lockweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压深测算单测：正例（压深未逾纸厚五分之三）/ 边界（恰抵上限、纸厚为一）/
 * 非法（负值、压深为零、纸厚为零）三类齐，断言均为具体值。
 */
class LockweightHostTest {

    private fun host() = LockweightHost()

    private fun model(pressDepth: Int, paperThickness: Int) =
        LockweightModel(pressDepth, paperThickness, 1700000000000L)

    @Test
    fun `ready shallow press keeps tall convex`() {
        val state = host().resolve(model(2, 10))
        assertTrue(state is LockweightState.Ready)
        val stats = (state as LockweightState.Ready).stats
        assertFalse(stats.punchedThrough)
        assertEquals(8, stats.convexHeight)
        assertEquals(6, stats.suggestedDepth)
        assertEquals(4, stats.safeMargin)
    }

    @Test
    fun `ready press lands exactly on the limit`() {
        val state = host().resolve(model(6, 10))
        val stats = (state as LockweightState.Ready).stats
        assertFalse(stats.punchedThrough)
        assertEquals(4, stats.convexHeight)
        assertEquals(6, stats.suggestedDepth)
        assertEquals(0, stats.safeMargin)
    }

    @Test
    fun `ready fifteen paper safe margin`() {
        val state = host().resolve(model(5, 15))
        val stats = (state as LockweightState.Ready).stats
        assertFalse(stats.punchedThrough)
        assertEquals(10, stats.convexHeight)
        assertEquals(9, stats.suggestedDepth)
        assertEquals(4, stats.safeMargin)
    }

    @Test
    fun `ready thin paper holds one press`() {
        val state = host().resolve(model(1, 5))
        val stats = (state as LockweightState.Ready).stats
        assertEquals(4, stats.convexHeight)
        assertEquals(3, stats.suggestedDepth)
        assertEquals(2, stats.safeMargin)
    }

    @Test
    fun `ready eight paper margin one`() {
        val state = host().resolve(model(3, 8))
        val stats = (state as LockweightState.Ready).stats
        assertEquals(5, stats.convexHeight)
        assertEquals(4, stats.suggestedDepth)
        assertEquals(1, stats.safeMargin)
    }

    @Test
    fun `degraded press seven punches through ten paper`() {
        val state = host().resolve(model(7, 10))
        assertTrue(state is LockweightState.Degraded)
        val stats = (state as LockweightState.Degraded).stats
        assertTrue(stats.punchedThrough)
        assertEquals(3, stats.convexHeight)
        assertEquals(6, stats.suggestedDepth)
        assertEquals(-1, stats.safeMargin)
    }

    @Test
    fun `degraded full depth clamps convex to zero`() {
        val state = host().resolve(model(10, 10))
        val stats = (state as LockweightState.Degraded).stats
        assertTrue(stats.punchedThrough)
        assertEquals(0, stats.convexHeight)
        assertEquals(6, stats.suggestedDepth)
        assertEquals(-4, stats.safeMargin)
    }

    @Test
    fun `degraded twenty paper deep press`() {
        val state = host().resolve(model(15, 20))
        val stats = (state as LockweightState.Degraded).stats
        assertTrue(stats.punchedThrough)
        assertEquals(5, stats.convexHeight)
        assertEquals(12, stats.suggestedDepth)
        assertEquals(-3, stats.safeMargin)
    }

    @Test
    fun `degraded press beyond paper clamps convex`() {
        val state = host().resolve(model(12, 10))
        val stats = (state as LockweightState.Degraded).stats
        assertTrue(stats.punchedThrough)
        assertEquals(0, stats.convexHeight)
        assertEquals(6, stats.suggestedDepth)
        assertEquals(-6, stats.safeMargin)
    }

    @Test
    fun `empty when paper thickness is zero`() {
        val state = host().resolve(model(3, 0))
        assertTrue(state is LockweightState.Empty)
    }

    @Test
    fun `empty when press depth is zero`() {
        val state = host().resolve(model(0, 10))
        assertTrue(state is LockweightState.Empty)
    }

    @Test
    fun `failed when press depth is negative`() {
        val state = host().resolve(model(-1, 10))
        assertTrue(state is LockweightState.Failed)
    }

    @Test
    fun `failed when paper thickness is negative`() {
        val state = host().resolve(model(3, -5))
        assertTrue(state is LockweightState.Failed)
    }

    @Test
    fun `failed negative press beats zero paper`() {
        val state = host().resolve(model(-2, 0))
        assertTrue(state is LockweightState.Failed)
    }

    @Test
    fun `boundary one paper one press degrades to zero convex`() {
        val state = host().resolve(model(1, 1))
        val stats = (state as LockweightState.Degraded).stats
        assertTrue(stats.punchedThrough)
        assertEquals(0, stats.convexHeight)
        assertEquals(0, stats.suggestedDepth)
        assertEquals(-1, stats.safeMargin)
    }

    @Test
    fun `boundary six paper three press stays ready`() {
        val state = host().resolve(model(3, 6))
        val stats = (state as LockweightState.Ready).stats
        assertFalse(stats.punchedThrough)
        assertEquals(3, stats.convexHeight)
        assertEquals(3, stats.suggestedDepth)
        assertEquals(0, stats.safeMargin)
    }

    @Test
    fun `ready four press on ten paper`() {
        val state = host().resolve(model(4, 10))
        val stats = (state as LockweightState.Ready).stats
        assertFalse(stats.punchedThrough)
        assertEquals(6, stats.convexHeight)
        assertEquals(6, stats.suggestedDepth)
        assertEquals(2, stats.safeMargin)
    }

    @Test
    fun `degraded eight press on ten paper`() {
        val state = host().resolve(model(8, 10))
        val stats = (state as LockweightState.Degraded).stats
        assertTrue(stats.punchedThrough)
        assertEquals(2, stats.convexHeight)
        assertEquals(6, stats.suggestedDepth)
        assertEquals(-2, stats.safeMargin)
    }

    @Test
    fun `ready two press on five paper`() {
        val state = host().resolve(model(2, 5))
        val stats = (state as LockweightState.Ready).stats
        assertFalse(stats.punchedThrough)
        assertEquals(3, stats.convexHeight)
        assertEquals(3, stats.suggestedDepth)
        assertEquals(1, stats.safeMargin)
    }

    @Test
    fun `degraded four press on five paper`() {
        val state = host().resolve(model(4, 5))
        val stats = (state as LockweightState.Degraded).stats
        assertTrue(stats.punchedThrough)
        assertEquals(1, stats.convexHeight)
        assertEquals(3, stats.suggestedDepth)
        assertEquals(-1, stats.safeMargin)
    }

    @Test
    fun `ready seven press on fifteen paper`() {
        val state = host().resolve(model(7, 15))
        val stats = (state as LockweightState.Ready).stats
        assertFalse(stats.punchedThrough)
        assertEquals(8, stats.convexHeight)
        assertEquals(9, stats.suggestedDepth)
        assertEquals(2, stats.safeMargin)
    }

    @Test
    fun `degraded twelve press on fifteen paper`() {
        val state = host().resolve(model(12, 15))
        val stats = (state as LockweightState.Degraded).stats
        assertTrue(stats.punchedThrough)
        assertEquals(3, stats.convexHeight)
        assertEquals(9, stats.suggestedDepth)
        assertEquals(-3, stats.safeMargin)
    }

    @Test
    fun `ready one press on eight paper`() {
        val state = host().resolve(model(1, 8))
        val stats = (state as LockweightState.Ready).stats
        assertFalse(stats.punchedThrough)
        assertEquals(7, stats.convexHeight)
        assertEquals(4, stats.suggestedDepth)
        assertEquals(3, stats.safeMargin)
    }

    @Test
    fun `degraded six press on eight paper`() {
        val state = host().resolve(model(6, 8))
        val stats = (state as LockweightState.Degraded).stats
        assertTrue(stats.punchedThrough)
        assertEquals(2, stats.convexHeight)
        assertEquals(4, stats.suggestedDepth)
        assertEquals(-2, stats.safeMargin)
    }

    @Test
    fun `degraded two press on two paper clamps convex`() {
        val state = host().resolve(model(2, 2))
        val stats = (state as LockweightState.Degraded).stats
        assertTrue(stats.punchedThrough)
        assertEquals(0, stats.convexHeight)
        assertEquals(1, stats.suggestedDepth)
        assertEquals(-1, stats.safeMargin)
    }
}
