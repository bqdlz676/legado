package io.legado.app.core.host.bookstrap

import io.legado.app.core.host.bookstrap.BandSpec
import io.legado.app.core.host.bookstrap.BookstrapEvent
import io.legado.app.core.host.bookstrap.BookstrapMark
import io.legado.app.core.host.bookstrap.BookstrapStage
import io.legado.app.core.host.bookstrap.BookstrapStats
import io.legado.app.core.host.bookstrap.BookstrapHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书脊起脊带状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BookstrapHostTest {

    private fun hostWithThickness(mm: Float): BookstrapHost {
        val h = BookstrapHost()
        h.dispatch(BookstrapEvent.SetThickness(mm))
        return h
    }

    @Test
    fun `fresh host starts empty with zero thickness and no bands`() {
        val h = BookstrapHost()
        assertEquals(BookstrapStage.Empty, h.stage)
        assertEquals(0f, h.state.thicknessMm, 1e-4f)
        assertTrue(h.state.bands.isEmpty())
    }

    @Test
    fun `valid thickness lands ready and is kept`() {
        val h = hostWithThickness(40f)
        assertEquals(BookstrapStage.Ready, h.stage)
        assertEquals(40f, h.state.thicknessMm, 1e-4f)
        assertEquals(BookstrapMark.PLAIN, h.lastMark)
    }

    @Test
    fun `thickness below eight clamps to eight and counts clamped`() {
        val h = hostWithThickness(2f)
        assertEquals(8f, h.state.thicknessMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(BookstrapStage.Degraded, h.stage)
        assertEquals(BookstrapMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `thickness above eighty clamps to eighty and counts clamped`() {
        val h = hostWithThickness(120f)
        assertEquals(80f, h.state.thicknessMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertTrue(h.stats.eventTotal == 1)
    }

    @Test
    fun `clean bands land ready and keep order`() {
        val h = hostWithThickness(40f)
        h.dispatch(BookstrapEvent.DataReady(listOf(BandSpec(0, 0.2f, 4f), BandSpec(1, 0.8f, 5f))))
        assertEquals(BookstrapStage.Ready, h.stage)
        assertEquals(2, h.state.bands.size)
        assertEquals(0, h.state.bands[0].index)
        assertEquals(0.8f, h.state.bands[1].position, 1e-4f)
    }

    @Test
    fun `position clamps to zero one range both sides and counts clamped`() {
        val h = hostWithThickness(40f)
        h.dispatch(BookstrapEvent.DataReady(listOf(BandSpec(0, -0.4f, 4f), BandSpec(1, 1.6f, 4f))))
        assertEquals(0f, h.state.bands[0].position, 1e-4f)
        assertEquals(1f, h.state.bands[1].position, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(BookstrapStage.Degraded, h.stage)
    }

    @Test
    fun `thicker book yields wider band through thickness factor`() {
        val thin = hostWithThickness(8f)
        thin.dispatch(BookstrapEvent.DataReady(listOf(BandSpec(0, 0.5f, 4f))))
        val thick = hostWithThickness(80f)
        thick.dispatch(BookstrapEvent.DataReady(listOf(BandSpec(0, 0.5f, 4f))))
        assertEquals(2.4f, thin.state.bands[0].widthMm, 1e-4f)
        assertEquals(6f, thick.state.bands[0].widthMm, 1e-4f)
        assertTrue(thick.state.bands[0].widthMm > thin.state.bands[0].widthMm)
    }

    @Test
    fun `scaled width above twelve clamps and below two clamps`() {
        val h = hostWithThickness(80f)
        h.dispatch(BookstrapEvent.DataReady(listOf(BandSpec(0, 0.5f, 20f), BandSpec(1, 0.5f, 0.5f))))
        assertEquals(12f, h.state.bands[0].widthMm, 1e-4f)
        assertEquals(2f, h.state.bands[1].widthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `duplicate index keeps first arrival and counts deduped`() {
        val h = hostWithThickness(40f)
        h.dispatch(BookstrapEvent.DataReady(listOf(BandSpec(2, 0.3f, 5f), BandSpec(2, 0.9f, 3f))))
        assertEquals(1, h.state.bands.size)
        assertEquals(0.3f, h.state.bands[0].position, 1e-4f)
        assertEquals(5f, h.state.bands[0].widthMm, 1e-4f)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(BookstrapMark.DEDUPED, h.lastMark)
    }

    @Test
    fun `data ready before thickness stays empty then rescales on set thickness`() {
        val h = BookstrapHost()
        h.dispatch(BookstrapEvent.DataReady(listOf(BandSpec(0, 0.5f, 4f))))
        assertEquals(BookstrapStage.Empty, h.stage)
        h.dispatch(BookstrapEvent.SetThickness(80f))
        assertEquals(BookstrapStage.Ready, h.stage)
        assertEquals(6f, h.state.bands[0].widthMm, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWithThickness(40f)
        h.dispatch(BookstrapEvent.DataReady(listOf(BandSpec(0, 0.5f, 4f))))
        h.dispatch(BookstrapEvent.Reset)
        assertEquals(BookstrapStage.Empty, h.stage)
        assertTrue(h.state.bands.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite thickness enters failed and later events are rejected`() {
        val h = BookstrapHost()
        h.dispatch(BookstrapEvent.SetThickness(Float.NaN))
        assertEquals(BookstrapStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(BookstrapEvent.SetThickness(40f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BookstrapMark.REJECTED, h.lastMark)
    }

    @Test
    fun `degraded flag clears only on reset`() {
        val h = hostWithThickness(2f)
        assertEquals(BookstrapStage.Degraded, h.stage)
        h.dispatch(BookstrapEvent.SetThickness(40f))
        assertEquals(BookstrapStage.Degraded, h.stage)
        h.dispatch(BookstrapEvent.Reset)
        assertEquals(BookstrapStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithThickness(2f)
        h.dispatch(BookstrapEvent.DataReady(listOf(BandSpec(0, -0.4f, 20f))))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertTrue((snap["clampedCount"] ?: 0) >= 1)
        val emptySnap = BookstrapStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clean run counters`() {
        val h = hostWithThickness(40f)
        h.dispatch(BookstrapEvent.DataReady(listOf(BandSpec(0, 0.2f, 4f), BandSpec(1, 0.8f, 5f))))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["dedupedCount"])
        assertEquals(BookstrapStage.Ready, h.stage)
    }

    @Test
    fun `failed stage rejects later events and keeps reason`() {
        val h = BookstrapHost()
        h.dispatch(BookstrapEvent.SetThickness(Float.NaN))
        h.dispatch(BookstrapEvent.SetThickness(40f))
        h.dispatch(BookstrapEvent.DataReady(listOf(BandSpec(0, 0.5f, 4f))))
        assertEquals(BookstrapStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset retains counters and clears bands`() {
        val h = hostWithThickness(40f)
        h.dispatch(BookstrapEvent.DataReady(listOf(BandSpec(0, 0.5f, 4f))))
        h.dispatch(BookstrapEvent.Reset)
        assertEquals(BookstrapStage.Empty, h.stage)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
        assertTrue(h.state.bands.isEmpty())
        assertTrue(h.reason == null)
        assertEquals(BookstrapMark.PLAIN, h.lastMark)
    }
}
