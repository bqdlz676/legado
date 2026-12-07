package io.legado.app.core.host.meandergap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 间隙测算单测：正例（隙宽于线宽）/ 边界（隙等于线宽、隙窄于线宽、零隙）/
 * 非法（线宽为零、间隙为负、线宽为负）三类齐，断言均为具体值。
 */
class MeanderGapHostTest {

    private fun host() = MeanderGapHost()

    private fun model(gap: Int, lineWidth: Int) =
        MeanderGapModel(gap, lineWidth, 1700000000000L)

    @Test
    fun `ready keeps gap when wider than line`() {
        val state = host().resolve(model(6, 4))
        assertTrue(state is MeanderGapState.Ready)
        val stats = (state as MeanderGapState.Ready).stats
        assertFalse(stats.stuck)
        assertEquals(6, stats.suggestedGap)
        assertEquals(10L, stats.totalOccupiedWidth)
    }

    @Test
    fun `stuck when gap equals line width`() {
        val state = host().resolve(model(4, 4))
        assertTrue(state is MeanderGapState.Degraded)
        val stats = (state as MeanderGapState.Degraded).stats
        assertTrue(stats.stuck)
        assertEquals(5, stats.suggestedGap)
        assertEquals(8L, stats.totalOccupiedWidth)
    }

    @Test
    fun `stuck when gap narrower than line`() {
        val state = host().resolve(model(2, 5))
        val stats = (state as MeanderGapState.Degraded).stats
        assertTrue(stats.stuck)
        assertEquals(6, stats.suggestedGap)
        assertEquals(7L, stats.totalOccupiedWidth)
    }

    @Test
    fun `zero gap stuck against positive line`() {
        val state = host().resolve(model(0, 3))
        val stats = (state as MeanderGapState.Degraded).stats
        assertTrue(stats.stuck)
        assertEquals(4, stats.suggestedGap)
        assertEquals(3L, stats.totalOccupiedWidth)
    }

    @Test
    fun `zero line width is empty`() {
        val state = host().resolve(model(5, 0))
        assertTrue(state is MeanderGapState.Empty)
    }

    @Test
    fun `negative gap is failed`() {
        val state = host().resolve(model(-1, 4))
        assertTrue(state is MeanderGapState.Failed)
    }

    @Test
    fun `negative line width is failed`() {
        val state = host().resolve(model(4, -2))
        assertTrue(state is MeanderGapState.Failed)
    }

    @Test
    fun `suggested gap stays current in ready state`() {
        val state = host().resolve(model(9, 4))
        val stats = (state as MeanderGapState.Ready).stats
        assertFalse(stats.stuck)
        assertEquals(9, stats.suggestedGap)
        assertEquals(13L, stats.totalOccupiedWidth)
    }

    @Test
    fun `total occupied width sums line and gap`() {
        val state = host().resolve(model(7, 3))
        val stats = (state as MeanderGapState.Ready).stats
        assertFalse(stats.stuck)
        assertEquals(7, stats.suggestedGap)
        assertEquals(10L, stats.totalOccupiedWidth)
    }

    @Test
    fun `stuck suggestion always one above line width`() {
        val state = host().resolve(model(1, 10))
        val stats = (state as MeanderGapState.Degraded).stats
        assertTrue(stats.stuck)
        assertEquals(11, stats.suggestedGap)
        assertEquals(11L, stats.totalOccupiedWidth)
    }

    @Test
    fun `ready boundary gap one above line`() {
        val state = host().resolve(model(5, 4))
        val stats = (state as MeanderGapState.Ready).stats
        assertFalse(stats.stuck)
        assertEquals(5, stats.suggestedGap)
        assertEquals(9L, stats.totalOccupiedWidth)
    }

    @Test
    fun `stuck gap below line suggests safe gap`() {
        val state = host().resolve(model(3, 4))
        val stats = (state as MeanderGapState.Degraded).stats
        assertTrue(stats.stuck)
        assertEquals(5, stats.suggestedGap)
        assertEquals(7L, stats.totalOccupiedWidth)
    }

    @Test
    fun `large values sum in long occupied width`() {
        val state = host().resolve(model(100000, 20000))
        val stats = (state as MeanderGapState.Ready).stats
        assertFalse(stats.stuck)
        assertEquals(100000, stats.suggestedGap)
        assertEquals(120000L, stats.totalOccupiedWidth)
    }

    @Test
    fun `negative gap beats zero line width to failed`() {
        val state = host().resolve(model(-1, 0))
        assertTrue(state is MeanderGapState.Failed)
    }

    @Test
    fun `degraded carries non null suggestion`() {
        val state = host().resolve(model(2, 5))
        val stats = (state as MeanderGapState.Degraded).stats
        assertEquals(6, stats.suggestedGap)
        assertTrue(stats.stuck)
    }

    @Test
    fun `zero gap on unit line stuck with suggestion two`() {
        val state = host().resolve(model(0, 1))
        val stats = (state as MeanderGapState.Degraded).stats
        assertTrue(stats.stuck)
        assertEquals(2, stats.suggestedGap)
        assertEquals(1L, stats.totalOccupiedWidth)
    }

    @Test
    fun `ready wide gap eight line three`() {
        val state = host().resolve(model(8, 3))
        val stats = (state as MeanderGapState.Ready).stats
        assertFalse(stats.stuck)
        assertEquals(8, stats.suggestedGap)
        assertEquals(11L, stats.totalOccupiedWidth)
    }

    @Test
    fun `stuck equal five five`() {
        val state = host().resolve(model(5, 5))
        val stats = (state as MeanderGapState.Degraded).stats
        assertTrue(stats.stuck)
        assertEquals(6, stats.suggestedGap)
        assertEquals(10L, stats.totalOccupiedWidth)
    }

    @Test
    fun `stuck narrow four nine`() {
        val state = host().resolve(model(4, 9))
        val stats = (state as MeanderGapState.Degraded).stats
        assertTrue(stats.stuck)
        assertEquals(10, stats.suggestedGap)
        assertEquals(13L, stats.totalOccupiedWidth)
    }

    @Test
    fun `ready six line two`() {
        val state = host().resolve(model(6, 2))
        val stats = (state as MeanderGapState.Ready).stats
        assertFalse(stats.stuck)
        assertEquals(6, stats.suggestedGap)
        assertEquals(8L, stats.totalOccupiedWidth)
    }

    @Test
    fun `stuck zero gap line two`() {
        val state = host().resolve(model(0, 2))
        val stats = (state as MeanderGapState.Degraded).stats
        assertTrue(stats.stuck)
        assertEquals(3, stats.suggestedGap)
        assertEquals(2L, stats.totalOccupiedWidth)
    }

    @Test
    fun `ready boundary gap three line two`() {
        val state = host().resolve(model(3, 2))
        val stats = (state as MeanderGapState.Ready).stats
        assertFalse(stats.stuck)
        assertEquals(3, stats.suggestedGap)
        assertEquals(5L, stats.totalOccupiedWidth)
    }

    @Test
    fun `stuck two line two equal`() {
        val state = host().resolve(model(2, 2))
        val stats = (state as MeanderGapState.Degraded).stats
        assertTrue(stats.stuck)
        assertEquals(3, stats.suggestedGap)
        assertEquals(4L, stats.totalOccupiedWidth)
    }

    @Test
    fun `large ready gap half line`() {
        val state = host().resolve(model(50000, 10000))
        val stats = (state as MeanderGapState.Ready).stats
        assertFalse(stats.stuck)
        assertEquals(50000, stats.suggestedGap)
        assertEquals(60000L, stats.totalOccupiedWidth)
    }

    @Test
    fun `degraded suggestion equals line plus one`() {
        val state = host().resolve(model(3, 7))
        val stats = (state as MeanderGapState.Degraded).stats
        assertTrue(stats.stuck)
        assertEquals(8, stats.suggestedGap)
        assertEquals(10L, stats.totalOccupiedWidth)
    }

    @Test
    fun `ready gap ten line six`() {
        val state = host().resolve(model(10, 6))
        val stats = (state as MeanderGapState.Ready).stats
        assertFalse(stats.stuck)
        assertEquals(10, stats.suggestedGap)
        assertEquals(16L, stats.totalOccupiedWidth)
    }
}
