package io.legado.app.core.host.slatorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 简序单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SlatorderHostTest {

    private fun hostLoaded(vararg values: Int, nowMs: Long = 1000L): SlatorderHost {
        val h = SlatorderHost()
        h.dispatch(SlatorderEvent.Load(values.toList(), nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty and trivially sorted`() {
        val h = SlatorderHost()
        assertEquals(SlatorderStage.Empty, h.stage)
        assertEquals(0, h.state.size)
        assertTrue(h.state.isSorted)
        assertEquals(-1, h.state.firstMisplaced)
        assertEquals(0, h.state.swapsNeeded)
    }

    @Test
    fun `sorted sequence is ready with zero swaps and no misplaced`() {
        val h = hostLoaded(1, 2, 3, 4)
        assertEquals(SlatorderStage.Ready, h.stage)
        assertTrue(h.state.isSorted)
        assertEquals(-1, h.state.firstMisplaced)
        assertEquals(0, h.state.swapsNeeded)
    }

    @Test
    fun `reversed sequence reports three inversions and first misplaced zero`() {
        val h = hostLoaded(3, 2, 1)
        assertFalse(h.state.isSorted)
        assertEquals(0, h.state.firstMisplaced)
        assertEquals(3, h.state.swapsNeeded)
    }

    @Test
    fun `one inversion lands first misplaced at index one`() {
        val h = hostLoaded(1, 3, 2, 4)
        assertEquals(1, h.state.firstMisplaced)
        assertEquals(1, h.state.swapsNeeded)
    }

    @Test
    fun `two element inverted needs one swap`() {
        val h = hostLoaded(2, 1)
        assertEquals(0, h.state.firstMisplaced)
        assertEquals(1, h.state.swapsNeeded)
    }

    @Test
    fun `single element is sorted with zero swaps`() {
        val h = hostLoaded(7)
        assertTrue(h.state.isSorted)
        assertEquals(-1, h.state.firstMisplaced)
        assertEquals(0, h.state.swapsNeeded)
    }

    @Test
    fun `empty load lands empty placeholder`() {
        val h = SlatorderHost()
        h.dispatch(SlatorderEvent.Load(emptyList(), 1000L))
        assertEquals(SlatorderStage.Empty, h.stage)
        assertEquals(1, h.stats.placeholderCount)
        assertEquals("sequence-empty", h.lastHint)
    }

    @Test
    fun `negative now ms fails invalid`() {
        val h = SlatorderHost()
        h.dispatch(SlatorderEvent.Load(listOf(1, 2), -1L))
        assertEquals(SlatorderStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `valid flag marks degraded and increments flagged count`() {
        val h = hostLoaded(1, 3, 2)
        h.dispatch(SlatorderEvent.Flag(1))
        assertEquals(SlatorderStage.Degraded, h.stage)
        assertTrue(h.state.flagged)
        assertEquals(1, h.stats.flaggedCount)
        assertEquals("flagged:1", h.lastHint)
    }

    @Test
    fun `flag out of range fails invalid`() {
        val h = hostLoaded(1, 3, 2)
        h.dispatch(SlatorderEvent.Flag(3))
        assertEquals(SlatorderStage.Failed, h.stage)
        assertEquals("index-out-of-range", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `flag before load fails invalid`() {
        val h = SlatorderHost()
        h.dispatch(SlatorderEvent.Flag(0))
        assertEquals(SlatorderStage.Failed, h.stage)
        assertEquals("no-sequence", h.lastHint)
    }

    @Test
    fun `equal duplicates count as sorted`() {
        val h = hostLoaded(2, 2, 2)
        assertTrue(h.state.isSorted)
        assertEquals(0, h.state.swapsNeeded)
    }

    @Test
    fun `mixed sequence counts three inversions`() {
        val h = hostLoaded(1, 4, 3, 2)
        assertEquals(1, h.state.firstMisplaced)
        assertEquals(3, h.state.swapsNeeded)
    }

    @Test
    fun `reset clears face back to empty`() {
        val h = hostLoaded(3, 2, 1)
        h.dispatch(SlatorderEvent.Reset)
        assertEquals(SlatorderStage.Empty, h.stage)
        assertEquals(0, h.state.size)
        assertEquals(-1, h.state.firstMisplaced)
    }

    @Test
    fun `reload after flag starts fresh unflagged`() {
        val h = hostLoaded(1, 3, 2)
        h.dispatch(SlatorderEvent.Flag(0))
        h.dispatch(SlatorderEvent.Load(listOf(1, 2, 3), 2000L))
        assertFalse(h.state.flagged)
        assertEquals(SlatorderStage.Ready, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostLoaded(1, 4, 3, 2)
        h.dispatch(SlatorderEvent.Flag(1))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["finishedCount"])
        assertEquals(1, snap["flaggedCount"])
        val emptySnap = SlatorderStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
