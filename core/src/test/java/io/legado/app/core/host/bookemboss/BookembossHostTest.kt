package io.legado.app.core.host.bookemboss

import io.legado.app.core.host.bookemboss.BookembossEvent
import io.legado.app.core.host.bookemboss.BookembossHost
import io.legado.app.core.host.bookemboss.BookembossMark
import io.legado.app.core.host.bookemboss.BookembossStage
import io.legado.app.core.host.bookemboss.BookembossStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 封面压印状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BookembossHostTest {

    @Test
    fun `fresh host is empty with zero offsets`() {
        val h = BookembossHost()
        assertEquals(BookembossStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.depthMm, 1e-6f)
        assertEquals(0f, h.state.highlightOffset, 1e-6f)
        assertEquals(0f, h.state.shadowOffset, 1e-6f)
    }

    @Test
    fun `set normal depth lands ready`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetDepth(0.5f))
        assertEquals(BookembossStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.depthMm, 1e-6f)
    }

    @Test
    fun `depth below lower bound clamps to zero point one`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetDepth(0.02f))
        assertEquals(0.1f, h.state.spec.depthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(BookembossMark.CLAMPED, h.lastMark)
        assertEquals(BookembossStage.Degraded, h.stage)
    }

    @Test
    fun `depth above upper bound clamps to one point two`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetDepth(2.0f))
        assertEquals(1.2f, h.state.spec.depthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `non positive depth counts flat with zero offsets`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetDepth(0f))
        assertEquals(1, h.stats.flatCount)
        assertEquals(BookembossMark.FLAT, h.lastMark)
        assertEquals(0f, h.state.highlightOffset, 1e-6f)
        assertEquals(0f, h.state.shadowOffset, 1e-6f)
        assertTrue(h.state.spec.depthMm <= 0f)
    }

    @Test
    fun `negative depth also counts flat`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetDepth(-0.4f))
        assertEquals(1, h.stats.flatCount)
        assertEquals(BookembossStage.Degraded, h.stage)
    }

    @Test
    fun `set normal light angle is stored as given`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetDepth(0.5f))
        h.dispatch(BookembossEvent.SetLight(45f))
        assertEquals(45f, h.state.spec.lightDeg, 1e-6f)
    }

    @Test
    fun `light angle above full circle wraps by modulo`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetLight(370f))
        assertEquals(10f, h.state.spec.lightDeg, 1e-6f)
        assertEquals(1, h.stats.wrappedCount)
        assertEquals(BookembossMark.WRAPPED, h.lastMark)
    }

    @Test
    fun `negative light angle wraps into positive range`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetLight(-90f))
        assertEquals(270f, h.state.spec.lightDeg, 1e-6f)
        assertEquals(1, h.stats.wrappedCount)
    }

    @Test
    fun `highlight equals depth times cosine times two and shadow negates`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetDepth(0.5f))
        h.dispatch(BookembossEvent.SetLight(0f))
        assertEquals(1.0f, h.state.highlightOffset, 1e-6f)
        assertEquals(-1.0f, h.state.shadowOffset, 1e-6f)
    }

    @Test
    fun `light ninety degrees yields zero offsets`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetDepth(0.8f))
        h.dispatch(BookembossEvent.SetLight(90f))
        assertEquals(0f, h.state.highlightOffset, 1e-6f)
        assertEquals(0f, h.state.shadowOffset, 1e-6f)
    }

    @Test
    fun `set light before depth does not crash and keeps zero offsets`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetLight(30f))
        assertEquals(BookembossStage.Empty, h.stage)
        assertEquals(0f, h.state.highlightOffset, 1e-6f)
    }

    @Test
    fun `nan depth is rejected`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetDepth(Float.NaN))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BookembossMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset clears spec but keeps accumulated stats`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetDepth(0.6f))
        h.dispatch(BookembossEvent.Reset)
        assertEquals(BookembossStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.depthMm, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetDepth(0.4f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = BookembossStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clean two-event run counters`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetDepth(0.5f))
        h.dispatch(BookembossEvent.SetLight(45f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["wrappedCount"])
        assertEquals(0, snap["flatCount"])
        assertEquals(BookembossStage.Ready, h.stage)
    }

    @Test
    fun `non finite light rejected`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetLight(Float.POSITIVE_INFINITY))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BookembossMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset keeps counters and clears offsets`() {
        val h = BookembossHost()
        h.dispatch(BookembossEvent.SetDepth(0.5f))
        h.dispatch(BookembossEvent.SetLight(370f))
        h.dispatch(BookembossEvent.Reset)
        assertEquals(BookembossStage.Empty, h.stage)
        assertEquals(0f, h.state.highlightOffset, 1e-6f)
        assertEquals(0f, h.state.shadowOffset, 1e-6f)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(1, h.stats.wrappedCount)
    }
}
