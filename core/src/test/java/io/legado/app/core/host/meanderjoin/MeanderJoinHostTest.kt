package io.legado.app.core.host.meanderjoin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 接头测算单测：正例（转角直段齐备）/ 边界（仅直段、仅转角、单段）/
 * 非法（段数为零、负值）三类齐，断言均为具体值。
 */
class MeanderJoinHostTest {

    private fun host() = MeanderJoinHost()

    private fun model(cornerCount: Int, straightCount: Int) =
        MeanderJoinModel(cornerCount, straightCount, 1700000000000L)

    @Test
    fun `ready sums segments and joints`() {
        val state = host().resolve(model(4, 4))
        assertTrue(state is MeanderJoinState.Ready)
        val stats = (state as MeanderJoinState.Ready).stats
        assertEquals(8, stats.totalSegments)
        assertEquals(8, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }

    @Test
    fun `ready mixed layout needs corner piece`() {
        val state = host().resolve(model(2, 3))
        val stats = (state as MeanderJoinState.Ready).stats
        assertEquals(5, stats.totalSegments)
        assertEquals(5, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }

    @Test
    fun `straight only is degraded without corner piece`() {
        val state = host().resolve(model(0, 6))
        assertTrue(state is MeanderJoinState.Degraded)
        val stats = (state as MeanderJoinState.Degraded).stats
        assertEquals(6, stats.totalSegments)
        assertEquals(6, stats.jointCount)
        assertFalse(stats.needsCornerPiece)
    }

    @Test
    fun `corner only is degraded missing straight`() {
        val state = host().resolve(model(4, 0))
        val stats = (state as MeanderJoinState.Degraded).stats
        assertEquals(4, stats.totalSegments)
        assertEquals(4, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }

    @Test
    fun `zero both segments is empty`() {
        val state = host().resolve(model(0, 0))
        assertTrue(state is MeanderJoinState.Empty)
    }

    @Test
    fun `negative corner count is failed`() {
        val state = host().resolve(model(-1, 4))
        assertTrue(state is MeanderJoinState.Failed)
    }

    @Test
    fun `negative straight count is failed`() {
        val state = host().resolve(model(4, -2))
        assertTrue(state is MeanderJoinState.Failed)
    }

    @Test
    fun `ready minimal one corner one straight`() {
        val state = host().resolve(model(1, 1))
        val stats = (state as MeanderJoinState.Ready).stats
        assertEquals(2, stats.totalSegments)
        assertEquals(2, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }

    @Test
    fun `degraded single straight reports one joint`() {
        val state = host().resolve(model(0, 1))
        val stats = (state as MeanderJoinState.Degraded).stats
        assertEquals(1, stats.totalSegments)
        assertEquals(1, stats.jointCount)
        assertFalse(stats.needsCornerPiece)
    }

    @Test
    fun `degraded three corners only report three joints`() {
        val state = host().resolve(model(3, 0))
        val stats = (state as MeanderJoinState.Degraded).stats
        assertEquals(3, stats.totalSegments)
        assertEquals(3, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }

    @Test
    fun `many segments joints equal total`() {
        val state = host().resolve(model(10, 20))
        val stats = (state as MeanderJoinState.Ready).stats
        assertEquals(30, stats.totalSegments)
        assertEquals(30, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }

    @Test
    fun `degraded two straights keep corner flag false`() {
        val state = host().resolve(model(0, 2))
        val stats = (state as MeanderJoinState.Degraded).stats
        assertEquals(2, stats.totalSegments)
        assertEquals(2, stats.jointCount)
        assertFalse(stats.needsCornerPiece)
    }

    @Test
    fun `one corner only still flags corner piece`() {
        val state = host().resolve(model(1, 0))
        val stats = (state as MeanderJoinState.Degraded).stats
        assertEquals(1, stats.totalSegments)
        assertEquals(1, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }

    @Test
    fun `ready one corner two straights`() {
        val state = host().resolve(model(1, 2))
        val stats = (state as MeanderJoinState.Ready).stats
        assertEquals(3, stats.totalSegments)
        assertEquals(3, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }

    @Test
    fun `degraded keeps stats for five straights`() {
        val state = host().resolve(model(0, 5))
        val stats = (state as MeanderJoinState.Degraded).stats
        assertEquals(5, stats.totalSegments)
        assertEquals(5, stats.jointCount)
        assertFalse(stats.needsCornerPiece)
    }

    @Test
    fun `ready equal five and five`() {
        val state = host().resolve(model(5, 5))
        val stats = (state as MeanderJoinState.Ready).stats
        assertEquals(10, stats.totalSegments)
        assertEquals(10, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }

    @Test
    fun `ready three corners two straights`() {
        val state = host().resolve(model(3, 2))
        val stats = (state as MeanderJoinState.Ready).stats
        assertEquals(5, stats.totalSegments)
        assertEquals(5, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }

    @Test
    fun `degraded seven straights only`() {
        val state = host().resolve(model(0, 7))
        val stats = (state as MeanderJoinState.Degraded).stats
        assertEquals(7, stats.totalSegments)
        assertEquals(7, stats.jointCount)
        assertFalse(stats.needsCornerPiece)
    }

    @Test
    fun `degraded two corners only`() {
        val state = host().resolve(model(2, 0))
        val stats = (state as MeanderJoinState.Degraded).stats
        assertEquals(2, stats.totalSegments)
        assertEquals(2, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }

    @Test
    fun `ready six corners six straights`() {
        val state = host().resolve(model(6, 6))
        val stats = (state as MeanderJoinState.Ready).stats
        assertEquals(12, stats.totalSegments)
        assertEquals(12, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }

    @Test
    fun `degraded four straights joints four`() {
        val state = host().resolve(model(0, 4))
        val stats = (state as MeanderJoinState.Degraded).stats
        assertEquals(4, stats.totalSegments)
        assertEquals(4, stats.jointCount)
        assertFalse(stats.needsCornerPiece)
    }

    @Test
    fun `ready one corner four straights`() {
        val state = host().resolve(model(1, 4))
        val stats = (state as MeanderJoinState.Ready).stats
        assertEquals(5, stats.totalSegments)
        assertEquals(5, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }

    @Test
    fun `degraded five corners only`() {
        val state = host().resolve(model(5, 0))
        val stats = (state as MeanderJoinState.Degraded).stats
        assertEquals(5, stats.totalSegments)
        assertEquals(5, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }

    @Test
    fun `ready nine corners one straight`() {
        val state = host().resolve(model(9, 1))
        val stats = (state as MeanderJoinState.Ready).stats
        assertEquals(10, stats.totalSegments)
        assertEquals(10, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }

    @Test
    fun `degraded zero corner three straights`() {
        val state = host().resolve(model(0, 3))
        val stats = (state as MeanderJoinState.Degraded).stats
        assertEquals(3, stats.totalSegments)
        assertEquals(3, stats.jointCount)
        assertFalse(stats.needsCornerPiece)
    }

    @Test
    fun `ready four corners one straight`() {
        val state = host().resolve(model(4, 1))
        val stats = (state as MeanderJoinState.Ready).stats
        assertEquals(5, stats.totalSegments)
        assertEquals(5, stats.jointCount)
        assertTrue(stats.needsCornerPiece)
    }
}
