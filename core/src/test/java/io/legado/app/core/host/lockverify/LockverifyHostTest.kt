package io.legado.app.core.host.lockverify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手势比对判定层单测：逐条对照判据，断言均为具体值——改坏行为即变红。
 */
class LockverifyHostTest {

    private fun ref(): List<GesturePoint> = listOf(
        GesturePoint(0, 0),
        GesturePoint(0, 1),
        GesturePoint(0, 2),
        GesturePoint(1, 2),
        GesturePoint(2, 2),
    )

    @Test
    fun `fresh host starts empty with no reference`() {
        val h = LockverifyHost()
        assertEquals(LockverifyStage.Empty, h.stage)
        assertTrue(h.state.reference.isEmpty())
        assertFalse(h.state.matched)
        assertEquals(VerifyReason.OK, h.state.reason)
    }

    @Test
    fun `valid reference loads into ready`() {
        val h = LockverifyHost()
        h.dispatch(LockverifyEvent.DataReady(ref()))
        assertEquals(LockverifyStage.Ready, h.stage)
        assertEquals(5, h.state.reference.size)
    }

    @Test
    fun `matching gesture passes with ok reason`() {
        val h = LockverifyHost()
        h.dispatch(LockverifyEvent.DataReady(ref()))
        h.dispatch(LockverifyEvent.Attempt(ref()))
        assertTrue(h.state.matched)
        assertEquals(VerifyReason.OK, h.state.reason)
        assertEquals(1, h.stats.matchedCount)
        assertEquals(1, h.state.attemptCount)
    }

    @Test
    fun `minimal four point gesture is accepted`() {
        val h = LockverifyHost()
        val four = listOf(
            GesturePoint(0, 0),
            GesturePoint(0, 1),
            GesturePoint(1, 1),
            GesturePoint(2, 2),
        )
        h.dispatch(LockverifyEvent.DataReady(four))
        assertEquals(LockverifyStage.Ready, h.stage)
        h.dispatch(LockverifyEvent.Attempt(four))
        assertTrue(h.state.matched)
    }

    @Test
    fun `three point gesture is rejected too short`() {
        val h = LockverifyHost()
        h.dispatch(LockverifyEvent.DataReady(ref()))
        val short = listOf(GesturePoint(0, 0), GesturePoint(0, 1), GesturePoint(0, 2))
        h.dispatch(LockverifyEvent.Attempt(short))
        assertFalse(h.state.matched)
        assertEquals(VerifyReason.TOO_SHORT, h.state.reason)
        assertEquals(LockverifyStage.Degraded, h.stage)
    }

    @Test
    fun `length mismatch keeps reason distinct from sequence mismatch`() {
        val h = LockverifyHost()
        h.dispatch(LockverifyEvent.DataReady(ref()))
        val four = listOf(
            GesturePoint(0, 0),
            GesturePoint(0, 1),
            GesturePoint(1, 1),
            GesturePoint(2, 2),
        )
        h.dispatch(LockverifyEvent.Attempt(four))
        assertEquals(VerifyReason.LENGTH_MISMATCH, h.state.reason)
    }

    @Test
    fun `same length different order is sequence mismatch`() {
        val h = LockverifyHost()
        h.dispatch(LockverifyEvent.DataReady(ref()))
        val swapped = listOf(
            GesturePoint(0, 2),
            GesturePoint(0, 1),
            GesturePoint(0, 0),
            GesturePoint(1, 2),
            GesturePoint(2, 2),
        )
        h.dispatch(LockverifyEvent.Attempt(swapped))
        assertEquals(VerifyReason.SEQUENCE_MISMATCH, h.state.reason)
        assertEquals(1, h.stats.mismatchCount)
    }

    @Test
    fun `empty input is rejected empty input`() {
        val h = LockverifyHost()
        h.dispatch(LockverifyEvent.DataReady(ref()))
        h.dispatch(LockverifyEvent.Attempt(emptyList()))
        assertEquals(VerifyReason.EMPTY_INPUT, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `point outside grid is rejected out of bounds`() {
        val h = LockverifyHost()
        h.dispatch(LockverifyEvent.DataReady(ref()))
        val bad = listOf(
            GesturePoint(0, 0),
            GesturePoint(0, 1),
            GesturePoint(1, 1),
            GesturePoint(3, 2),
        )
        h.dispatch(LockverifyEvent.Attempt(bad))
        assertEquals(VerifyReason.OUT_OF_BOUNDS, h.state.reason)
    }

    @Test
    fun `negative coordinate is also out of bounds`() {
        val h = LockverifyHost()
        h.dispatch(LockverifyEvent.DataReady(ref()))
        val bad = listOf(
            GesturePoint(-1, 0),
            GesturePoint(0, 1),
            GesturePoint(1, 1),
            GesturePoint(2, 2),
        )
        h.dispatch(LockverifyEvent.Attempt(bad))
        assertEquals(VerifyReason.OUT_OF_BOUNDS, h.state.reason)
    }

    @Test
    fun `repeated point is rejected duplicate`() {
        val h = LockverifyHost()
        h.dispatch(LockverifyEvent.DataReady(ref()))
        val dup = listOf(
            GesturePoint(0, 0),
            GesturePoint(0, 0),
            GesturePoint(1, 1),
            GesturePoint(2, 2),
        )
        h.dispatch(LockverifyEvent.Attempt(dup))
        assertEquals(VerifyReason.DUPLICATE_POINT, h.state.reason)
    }

    @Test
    fun `attempt before reference reports no reference`() {
        val h = LockverifyHost()
        h.dispatch(LockverifyEvent.Attempt(ref()))
        assertEquals(VerifyReason.NO_REFERENCE, h.state.reason)
        assertEquals(LockverifyStage.Empty, h.stage)
    }

    @Test
    fun `reference with duplicate point fails to register`() {
        val h = LockverifyHost()
        val dupRef = listOf(
            GesturePoint(0, 0),
            GesturePoint(0, 0),
            GesturePoint(1, 1),
            GesturePoint(2, 2),
        )
        h.dispatch(LockverifyEvent.DataReady(dupRef))
        assertEquals(VerifyReason.DUPLICATE_POINT, h.state.reason)
        assertTrue(h.state.reference.isEmpty())
    }

    @Test
    fun `five consecutive mismatches enter failed lockout`() {
        val h = LockverifyHost()
        h.dispatch(LockverifyEvent.DataReady(ref()))
        val wrong = listOf(
            GesturePoint(0, 2),
            GesturePoint(0, 1),
            GesturePoint(0, 0),
            GesturePoint(1, 2),
            GesturePoint(2, 2),
        )
        repeat(5) { h.dispatch(LockverifyEvent.Attempt(wrong)) }
        assertEquals(LockverifyStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        h.dispatch(LockverifyEvent.Attempt(ref()))
        assertFalse(h.state.matched)
    }

    @Test
    fun `reset clears reference attempts and lockout`() {
        val h = LockverifyHost()
        h.dispatch(LockverifyEvent.DataReady(ref()))
        repeat(5) {
            h.dispatch(LockverifyEvent.Attempt(listOf(
                GesturePoint(0, 2),
                GesturePoint(0, 1),
                GesturePoint(0, 0),
                GesturePoint(1, 2),
                GesturePoint(2, 2),
            )))
        }
        h.dispatch(LockverifyEvent.Reset)
        assertEquals(LockverifyStage.Empty, h.stage)
        assertTrue(h.state.reference.isEmpty())
        assertEquals(0, h.state.attemptCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = LockverifyHost()
        h.dispatch(LockverifyEvent.DataReady(ref()))
        h.dispatch(LockverifyEvent.Attempt(ref()))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["matchedCount"])
        assertTrue(LockverifyStats.Empty.snapshot().values.all { it == 0 })
    }
}
