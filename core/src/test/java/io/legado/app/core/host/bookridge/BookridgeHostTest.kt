package io.legado.app.core.host.bookridge

import io.legado.app.core.host.bookridge.BookridgeEvent
import io.legado.app.core.host.bookridge.BookridgeHost
import io.legado.app.core.host.bookridge.BookridgeMark
import io.legado.app.core.host.bookridge.BookridgeStage
import io.legado.app.core.host.bookridge.BookridgeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书脊棱状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BookridgeHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = BookridgeHost()
        assertEquals(BookridgeStage.Empty, h.stage)
        assertEquals(0f, h.state.ridgeDepth, 1e-4f)
    }

    @Test
    fun `set thickness yields ready with depth three and highlight one point seven`() {
        val h = BookridgeHost()
        h.dispatch(BookridgeEvent.SetThickness(20f))
        assertEquals(BookridgeStage.Ready, h.stage)
        assertEquals(3f, h.state.ridgeDepth, 1e-4f)
        assertEquals(1.7f, h.state.highlightDp, 1e-4f)
    }

    @Test
    fun `depth reaches six at eighty millimetres and two point four at eight`() {
        val h = BookridgeHost()
        h.dispatch(BookridgeEvent.SetThickness(80f))
        assertEquals(6f, h.state.ridgeDepth, 1e-4f)
        h.dispatch(BookridgeEvent.SetThickness(8f))
        assertEquals(2.4f, h.state.ridgeDepth, 1e-4f)
    }

    @Test
    fun `thickness below min and above max are clamped and degraded`() {
        val h = BookridgeHost()
        h.dispatch(BookridgeEvent.SetThickness(4f))
        assertEquals(8f, h.state.spec.thicknessMm, 1e-4f)
        h.dispatch(BookridgeEvent.SetThickness(90f))
        assertEquals(80f, h.state.spec.thicknessMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(BookridgeStage.Degraded, h.stage)
    }

    @Test
    fun `volume below one falls back to one and counts invalid`() {
        val h = BookridgeHost()
        h.dispatch(BookridgeEvent.SetThickness(20f))
        h.dispatch(BookridgeEvent.SetVolume(0))
        assertEquals(1, h.state.spec.volumeNo)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(BookridgeMark.INVALID, h.lastMark)
        assertEquals(BookridgeStage.Degraded, h.stage)
    }

    @Test
    fun `highlight grows with volume and caps at six`() {
        val h = BookridgeHost()
        h.dispatch(BookridgeEvent.SetThickness(20f))
        h.dispatch(BookridgeEvent.SetVolume(20))
        assertEquals(5.5f, h.state.highlightDp, 1e-4f)
        h.dispatch(BookridgeEvent.SetVolume(30))
        assertEquals(6f, h.state.highlightDp, 1e-4f)
    }

    @Test
    fun `repeated identical thickness is idempotent`() {
        val h = BookridgeHost()
        h.dispatch(BookridgeEvent.SetThickness(20f))
        h.dispatch(BookridgeEvent.SetThickness(20f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(BookridgeMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `repeated identical volume is idempotent`() {
        val h = BookridgeHost()
        h.dispatch(BookridgeEvent.SetThickness(20f))
        h.dispatch(BookridgeEvent.SetVolume(1))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(BookridgeMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting volume before thickness stays empty`() {
        val h = BookridgeHost()
        h.dispatch(BookridgeEvent.SetVolume(3))
        assertEquals(BookridgeStage.Empty, h.stage)
        assertEquals(3, h.state.spec.volumeNo)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = BookridgeHost()
        h.dispatch(BookridgeEvent.SetThickness(40f))
        h.dispatch(BookridgeEvent.SetVolume(2))
        h.dispatch(BookridgeEvent.Reset)
        assertEquals(BookridgeStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite thickness enters failed and later events are rejected`() {
        val h = BookridgeHost()
        h.dispatch(BookridgeEvent.SetThickness(Float.NEGATIVE_INFINITY))
        assertEquals(BookridgeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(BookridgeEvent.SetThickness(20f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BookridgeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = BookridgeHost()
        h.dispatch(BookridgeEvent.SetThickness(90f))
        h.dispatch(BookridgeEvent.SetVolume(-2))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["invalidCount"])
        val emptySnap = BookridgeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clean ready run counters`() {
        val h = BookridgeHost()
        h.dispatch(BookridgeEvent.SetThickness(20f))
        h.dispatch(BookridgeEvent.SetVolume(2))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["idempotentCount"])
        assertEquals(BookridgeStage.Ready, h.stage)
    }

    @Test
    fun `failed stage rejects both later events`() {
        val h = BookridgeHost()
        h.dispatch(BookridgeEvent.SetThickness(Float.NaN))
        h.dispatch(BookridgeEvent.SetThickness(20f))
        h.dispatch(BookridgeEvent.SetVolume(3))
        assertEquals(BookridgeStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(BookridgeMark.REJECTED, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset retains counters and clears reason`() {
        val h = BookridgeHost()
        h.dispatch(BookridgeEvent.SetThickness(40f))
        h.dispatch(BookridgeEvent.SetVolume(2))
        h.dispatch(BookridgeEvent.Reset)
        assertEquals(BookridgeStage.Empty, h.stage)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.successCount)
        assertTrue(h.reason == null)
        assertEquals(BookridgeMark.PLAIN, h.lastMark)
        assertEquals(0f, h.state.ridgeDepth, 1e-4f)
    }
}
