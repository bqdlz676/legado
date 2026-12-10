package io.legado.app.core.host.bookcorner

import io.legado.app.core.host.bookcorner.BookcornerEvent
import io.legado.app.core.host.bookcorner.BookcornerMark
import io.legado.app.core.host.bookcorner.BookcornerStage
import io.legado.app.core.host.bookcorner.BookcornerHost
import io.legado.app.core.host.bookcorner.BookcornerStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书角折页状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BookcornerHostTest {

    @Test
    fun `fresh host starts empty with zero angle and not foldable`() {
        val h = BookcornerHost()
        assertEquals(BookcornerStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.angleDeg, 1e-4f)
        assertFalse(h.state.spec.marked)
        assertFalse(h.state.foldable)
    }

    @Test
    fun `set angle seeds condition and lands ready`() {
        val h = BookcornerHost()
        h.dispatch(BookcornerEvent.SetAngle(30f))
        assertEquals(BookcornerStage.Ready, h.stage)
        assertEquals(30f, h.state.spec.angleDeg, 1e-4f)
        assertTrue(h.state.foldable)
    }

    @Test
    fun `angle below zero clamps to zero and counts clamped`() {
        val h = BookcornerHost()
        h.dispatch(BookcornerEvent.SetAngle(-20f))
        assertEquals(0f, h.state.spec.angleDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(BookcornerStage.Degraded, h.stage)
    }

    @Test
    fun `angle above one eighty clamps to one eighty`() {
        val h = BookcornerHost()
        h.dispatch(BookcornerEvent.SetAngle(220f))
        assertEquals(180f, h.state.spec.angleDeg, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `marking forces full fold and counts forced`() {
        val h = BookcornerHost()
        h.dispatch(BookcornerEvent.SetAngle(30f))
        h.dispatch(BookcornerEvent.SetMarked(true))
        assertEquals(180f, h.state.spec.angleDeg, 1e-4f)
        assertTrue(h.state.spec.marked)
        assertEquals(1, h.stats.forcedCount)
        assertEquals(BookcornerMark.FORCED, h.lastMark)
    }

    @Test
    fun `marking before condition known is rejected and stays empty`() {
        val h = BookcornerHost()
        h.dispatch(BookcornerEvent.SetMarked(true))
        assertEquals(BookcornerStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BookcornerMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.angleDeg, 1e-4f)
        assertFalse(h.state.foldable)
    }

    @Test
    fun `marking at zero angle clears the mark and counts cleared`() {
        val h = BookcornerHost()
        h.dispatch(BookcornerEvent.SetAngle(0f))
        h.dispatch(BookcornerEvent.SetMarked(true))
        assertFalse(h.state.spec.marked)
        assertEquals(1, h.stats.clearedCount)
        assertEquals(BookcornerMark.CLEARED, h.lastMark)
        assertFalse(h.state.foldable)
    }

    @Test
    fun `repeating same angle is idempotent and does not change state`() {
        val h = BookcornerHost()
        h.dispatch(BookcornerEvent.SetAngle(40f))
        h.dispatch(BookcornerEvent.SetAngle(40f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(BookcornerMark.IDEMPOTENT, h.lastMark)
        assertEquals(40f, h.state.spec.angleDeg, 1e-4f)
    }

    @Test
    fun `marked corner forces full fold even when a new angle arrives`() {
        val h = BookcornerHost()
        h.dispatch(BookcornerEvent.SetAngle(30f))
        h.dispatch(BookcornerEvent.SetMarked(true))
        h.dispatch(BookcornerEvent.SetAngle(60f))
        assertEquals(180f, h.state.spec.angleDeg, 1e-4f)
        assertEquals(2, h.stats.forcedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = BookcornerHost()
        h.dispatch(BookcornerEvent.SetAngle(30f))
        h.dispatch(BookcornerEvent.SetMarked(true))
        h.dispatch(BookcornerEvent.Reset)
        assertEquals(BookcornerStage.Empty, h.stage)
        assertFalse(h.state.foldable)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite angle enters failed and later events are rejected`() {
        val h = BookcornerHost()
        h.dispatch(BookcornerEvent.SetAngle(Float.POSITIVE_INFINITY))
        assertEquals(BookcornerStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(BookcornerEvent.SetMarked(false))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BookcornerMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = BookcornerHost()
        h.dispatch(BookcornerEvent.SetAngle(220f))
        h.dispatch(BookcornerEvent.SetAngle(220f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = BookcornerStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clean ready run success counters`() {
        val h = BookcornerHost()
        h.dispatch(BookcornerEvent.SetAngle(30f))
        h.dispatch(BookcornerEvent.SetAngle(50f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["forcedCount"])
        assertEquals(0, snap["clearedCount"])
        assertEquals(BookcornerStage.Ready, h.stage)
    }

    @Test
    fun `reset reopens empty and rejects marked`() {
        val h = BookcornerHost()
        h.dispatch(BookcornerEvent.SetAngle(30f))
        h.dispatch(BookcornerEvent.Reset)
        assertEquals(BookcornerStage.Empty, h.stage)
        h.dispatch(BookcornerEvent.SetMarked(true))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BookcornerMark.REJECTED, h.lastMark)
        assertFalse(h.state.foldable)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `non finite angle fails`() {
        val h = BookcornerHost()
        h.dispatch(BookcornerEvent.SetAngle(Float.NaN))
        assertEquals(BookcornerStage.Failed, h.stage)
        assertEquals(BookcornerMark.INVALID, h.lastMark)
    }
}
