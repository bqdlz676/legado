package io.legado.app.core.host.booktassel

import io.legado.app.core.host.booktassel.BooktasselEvent
import io.legado.app.core.host.booktassel.BooktasselHost
import io.legado.app.core.host.booktassel.BooktasselMark
import io.legado.app.core.host.booktassel.BooktasselStage
import io.legado.app.core.host.booktassel.BooktasselStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书签穗状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BooktasselHostTest {

    private fun hostWithLength(v: Float): BooktasselHost {
        val h = BooktasselHost()
        h.dispatch(BooktasselEvent.SetLength(v))
        return h
    }

    @Test
    fun `fresh host starts empty with zero spec and plain phase`() {
        val h = BooktasselHost()
        assertEquals(BooktasselStage.Empty, h.stage)
        assertEquals(0, h.state.spec.strandCount)
        assertEquals(0f, h.state.spec.lengthCm, 1e-4f)
        assertEquals(0f, h.state.phase, 1e-4f)
        assertFalse(h.state.tangled)
    }

    @Test
    fun `valid length lands ready and strand count is ceil of length`() {
        val h = hostWithLength(5.2f)
        assertEquals(BooktasselStage.Ready, h.stage)
        assertEquals(5.2f, h.state.spec.lengthCm, 1e-4f)
        assertEquals(6, h.state.spec.strandCount)
        assertEquals(BooktasselMark.PLAIN, h.lastMark)
    }

    @Test
    fun `length below two clamps to two and counts clamped`() {
        val h = hostWithLength(1f)
        assertEquals(2f, h.state.spec.lengthCm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(BooktasselStage.Degraded, h.stage)
    }

    @Test
    fun `length above twelve clamps to twelve and strand stays within cap`() {
        val h = hostWithLength(15f)
        assertEquals(12f, h.state.spec.lengthCm, 1e-4f)
        assertEquals(12, h.state.spec.strandCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `swing accumulates phase and wraps into zero one range`() {
        val h = hostWithLength(5f)
        h.dispatch(BooktasselEvent.Swing(0.6f))
        h.dispatch(BooktasselEvent.Swing(0.5f))
        assertEquals(0.1f, h.state.phase, 1e-4f)
        assertTrue(h.state.phase >= 0f)
        assertTrue(h.state.phase < 1f)
    }

    @Test
    fun `non positive swing delta is rejected and phase untouched`() {
        val h = hostWithLength(5f)
        h.dispatch(BooktasselEvent.Swing(0f))
        h.dispatch(BooktasselEvent.Swing(-0.4f))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0f, h.state.phase, 1e-4f)
        assertEquals(BooktasselMark.REJECTED, h.lastMark)
    }

    @Test
    fun `strands over eight and length over ten tangle the tassel`() {
        val h = hostWithLength(11.5f)
        assertTrue(h.state.tangled)
        assertEquals(12, h.state.spec.strandCount)
        assertEquals(1, h.stats.tangledCount)
        assertEquals(BooktasselStage.Degraded, h.stage)
        assertEquals(BooktasselMark.TANGLED, h.lastMark)
    }

    @Test
    fun `high strands but length at ten does not tangle`() {
        val h = hostWithLength(9.9f)
        assertFalse(h.state.tangled)
        assertEquals(10, h.state.spec.strandCount)
        assertEquals(0, h.stats.tangledCount)
    }

    @Test
    fun `repeated identical length is idempotent and does not bump success`() {
        val h = hostWithLength(6f)
        val successBefore = h.stats.successCount
        h.dispatch(BooktasselEvent.SetLength(6f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(successBefore, h.stats.successCount)
        assertEquals(BooktasselMark.IDEMPOTENT, h.lastMark)
        assertEquals(6, h.state.spec.strandCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithLength(6f)
        h.dispatch(BooktasselEvent.Swing(0.3f))
        h.dispatch(BooktasselEvent.Reset)
        assertEquals(BooktasselStage.Empty, h.stage)
        assertEquals(0f, h.state.phase, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.successCount > 0)
    }

    @Test
    fun `non finite length enters failed and later events are rejected`() {
        val h = BooktasselHost()
        h.dispatch(BooktasselEvent.SetLength(Float.POSITIVE_INFINITY))
        assertEquals(BooktasselStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(BooktasselEvent.SetLength(5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BooktasselMark.REJECTED, h.lastMark)
    }

    @Test
    fun `swing before length set accumulates phase but stays empty`() {
        val h = BooktasselHost()
        h.dispatch(BooktasselEvent.Swing(0.4f))
        assertEquals(0.4f, h.state.phase, 1e-4f)
        assertEquals(BooktasselStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithLength(11.5f)
        h.dispatch(BooktasselEvent.SetLength(11.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertTrue((snap["tangledCount"] ?: 0) >= 1)
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = BooktasselStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertEquals(0, BooktasselStats.Empty.eventTotal)
    }

    @Test
    fun `clean run counters`() {
        val h = hostWithLength(5f)
        h.dispatch(BooktasselEvent.Swing(0.3f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["tangledCount"])
        assertEquals(0, snap["idempotentCount"])
        assertEquals(BooktasselStage.Ready, h.stage)
    }

    @Test
    fun `failed stage rejects later events and keeps reason`() {
        val h = BooktasselHost()
        h.dispatch(BooktasselEvent.SetLength(Float.POSITIVE_INFINITY))
        h.dispatch(BooktasselEvent.SetLength(5f))
        h.dispatch(BooktasselEvent.Swing(0.3f))
        assertEquals(BooktasselStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset retains counters and clears phase`() {
        val h = hostWithLength(6f)
        h.dispatch(BooktasselEvent.Swing(0.3f))
        h.dispatch(BooktasselEvent.Reset)
        assertEquals(BooktasselStage.Empty, h.stage)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
        assertEquals(0f, h.state.phase, 1e-4f)
        assertTrue(h.reason == null)
        assertEquals(BooktasselMark.PLAIN, h.lastMark)
    }

    @Test
    fun `length exactly ten does not tangle`() {
        val h = hostWithLength(10f)
        assertFalse(h.state.tangled)
        assertEquals(10, h.state.spec.strandCount)
    }
}
