package io.legado.app.core.host.readingbouleuterion

import io.legado.app.core.host.readingbouleuterion.ReadingbouleuterionEvent
import io.legado.app.core.host.readingbouleuterion.ReadingbouleuterionHost
import io.legado.app.core.host.readingbouleuterion.ReadingbouleuterionMark
import io.legado.app.core.host.readingbouleuterion.ReadingbouleuterionStage
import io.legado.app.core.host.readingbouleuterion.ReadingbouleuterionStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读议事厅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingbouleuterionHostTest {

    @Test
    fun `fresh host starts empty with zero projection and no sight blocked`() {
        val h = ReadingbouleuterionHost()
        assertEquals(ReadingbouleuterionStage.Empty, h.stage)
        assertEquals(0f, h.state.projection, 1e-4f)
        assertFalse(h.state.sightBlocked)
    }

    @Test
    fun `set rings seeds condition and leaves host non empty`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(8))
        assertTrue(h.stage != ReadingbouleuterionStage.Empty)
        assertEquals(8, h.state.spec.seatRings)
    }

    @Test
    fun `moderate rings and dais land ready without sight blocked`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(8))
        h.dispatch(ReadingbouleuterionEvent.SetDais(1100))
        // 8/16×0.6 + 1100/2000×0.4 = 0.30 + 0.22 = 0.52，讲台 1100mm 不大于 1200mm。
        assertEquals(0.52f, h.state.projection, 1e-4f)
        assertFalse(h.state.sightBlocked)
        assertEquals(ReadingbouleuterionStage.Ready, h.stage)
    }

    @Test
    fun `projection blends rings and dais parts`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(12))
        h.dispatch(ReadingbouleuterionEvent.SetDais(1100))
        // 12/16×0.6 + 1100/2000×0.4 = 0.45 + 0.22 = 0.67。
        assertEquals(0.67f, h.state.projection, 1e-4f)
    }

    @Test
    fun `rings below two clamp to two and count clamped`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(-5))
        assertEquals(2, h.state.spec.seatRings)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingbouleuterionMark.CLAMPED, h.lastMark)
        assertEquals(ReadingbouleuterionStage.Degraded, h.stage)
    }

    @Test
    fun `rings above sixteen clamp to sixteen`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(20))
        assertEquals(16, h.state.spec.seatRings)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dais below two hundred millimeters clamps to two hundred`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(8))
        h.dispatch(ReadingbouleuterionEvent.SetDais(100))
        assertEquals(200, h.state.spec.daisHeightMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dais above two thousand millimeters clamps to two thousand`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(8))
        h.dispatch(ReadingbouleuterionEvent.SetDais(2500))
        assertEquals(2000, h.state.spec.daisHeightMm)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dais above one thousand two hundred is flagged sight blocked`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(8))
        h.dispatch(ReadingbouleuterionEvent.SetDais(1300))
        assertTrue(h.state.sightBlocked)
        assertEquals(1, h.stats.sightBlockedCount)
        assertEquals(ReadingbouleuterionMark.SIGHTBLOCKED, h.lastMark)
        assertEquals(ReadingbouleuterionStage.Degraded, h.stage)
    }

    @Test
    fun `dais exactly one thousand two hundred does not block sight`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(8))
        h.dispatch(ReadingbouleuterionEvent.SetDais(1200))
        assertFalse(h.state.sightBlocked)
        assertEquals(0, h.stats.sightBlockedCount)
    }

    @Test
    fun `repeating same rings and dais is idempotent`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(8))
        h.dispatch(ReadingbouleuterionEvent.SetDais(1100))
        h.dispatch(ReadingbouleuterionEvent.SetRings(8))
        h.dispatch(ReadingbouleuterionEvent.SetDais(1100))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingbouleuterionMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.52f, h.state.projection, 1e-4f)
    }

    @Test
    fun `dais before rings is rejected and stays empty`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetDais(1100))
        assertEquals(ReadingbouleuterionStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingbouleuterionMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(8))
        h.dispatch(ReadingbouleuterionEvent.SetDais(1100))
        h.dispatch(ReadingbouleuterionEvent.Reset)
        assertEquals(ReadingbouleuterionStage.Empty, h.stage)
        assertEquals(0f, h.state.projection, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(20))
        h.dispatch(ReadingbouleuterionEvent.SetRings(8))
        assertEquals(ReadingbouleuterionStage.Degraded, h.stage)
    }

    @Test
    fun `max input blends to full projection`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(16))
        h.dispatch(ReadingbouleuterionEvent.SetDais(2000))
        assertEquals(1.0f, h.state.projection, 1e-4f)
    }

    @Test
    fun `min input blends to low projection`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(2))
        h.dispatch(ReadingbouleuterionEvent.SetDais(200))
        // 2/16×0.6 + 200/2000×0.4 = 0.075 + 0.04 = 0.115。
        assertEquals(0.115f, h.state.projection, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(20))
        h.dispatch(ReadingbouleuterionEvent.SetDais(1100))
        h.dispatch(ReadingbouleuterionEvent.SetDais(1100))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingbouleuterionStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(8))
        h.dispatch(ReadingbouleuterionEvent.SetDais(1100))
        h.dispatch(ReadingbouleuterionEvent.SetDais(1100))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `sight blocked counted once when rings re-dispatched after blocked`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(8))
        h.dispatch(ReadingbouleuterionEvent.SetDais(1300))
        h.dispatch(ReadingbouleuterionEvent.SetRings(10))
        assertTrue(h.state.sightBlocked)
        assertEquals(1, h.stats.sightBlockedCount)
    }

    @Test
    fun `sight blocked clears when dais lowered`() {
        val h = ReadingbouleuterionHost()
        h.dispatch(ReadingbouleuterionEvent.SetRings(8))
        h.dispatch(ReadingbouleuterionEvent.SetDais(1300))
        assertTrue(h.state.sightBlocked)
        h.dispatch(ReadingbouleuterionEvent.SetDais(1100))
        assertFalse(h.state.sightBlocked)
        assertEquals(1, h.stats.sightBlockedCount)
        assertEquals(0.52f, h.state.projection, 1e-4f)
        assertEquals(ReadingbouleuterionStage.Degraded, h.stage)
    }
}
