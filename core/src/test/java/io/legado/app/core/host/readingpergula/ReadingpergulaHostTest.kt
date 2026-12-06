package io.legado.app.core.host.readingpergula

import io.legado.app.core.host.readingpergula.ReadingpergulaEvent
import io.legado.app.core.host.readingpergula.ReadingpergulaHost
import io.legado.app.core.host.readingpergula.ReadingpergulaMark
import io.legado.app.core.host.readingpergula.ReadingpergulaStage
import io.legado.app.core.host.readingpergula.ReadingpergulaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读前廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingpergulaHostTest {

    @Test
    fun `fresh host starts empty with baseline spec and zero shade`() {
        val h = ReadingpergulaHost()
        assertEquals(ReadingpergulaStage.Empty, h.stage)
        assertEquals(2, h.state.spec.colonnade)
        assertEquals(0.5f, h.state.spec.eaveSpanM, 1e-4f)
        assertEquals(0f, h.state.shade, 1e-4f)
        assertFalse(h.state.leaking)
    }

    @Test
    fun `set colonnade seeds condition and lands ready`() {
        val h = ReadingpergulaHost()
        h.dispatch(ReadingpergulaEvent.SetColonnade(20))
        assertEquals(ReadingpergulaStage.Ready, h.stage)
        assertEquals(20, h.state.spec.colonnade)
        assertFalse(h.state.leaking)
    }

    @Test
    fun `colonnade below two clamps to two and counts clamped`() {
        val h = ReadingpergulaHost()
        h.dispatch(ReadingpergulaEvent.SetColonnade(0))
        assertEquals(2, h.state.spec.colonnade)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingpergulaStage.Degraded, h.stage)
        assertEquals(ReadingpergulaMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `colonnade above forty clamps to forty`() {
        val h = ReadingpergulaHost()
        h.dispatch(ReadingpergulaEvent.SetColonnade(60))
        assertEquals(40, h.state.spec.colonnade)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `span below half meter clamps to half meter`() {
        val h = ReadingpergulaHost()
        h.dispatch(ReadingpergulaEvent.SetColonnade(20))
        h.dispatch(ReadingpergulaEvent.SetSpan(0.2f))
        assertEquals(0.5f, h.state.spec.eaveSpanM, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingpergulaStage.Degraded, h.stage)
    }

    @Test
    fun `span above six clamps to six`() {
        val h = ReadingpergulaHost()
        h.dispatch(ReadingpergulaEvent.SetColonnade(20))
        h.dispatch(ReadingpergulaEvent.SetSpan(8f))
        assertEquals(6f, h.state.spec.eaveSpanM, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `span below one point five leaks and counts leaking`() {
        val h = ReadingpergulaHost()
        h.dispatch(ReadingpergulaEvent.SetColonnade(20))
        h.dispatch(ReadingpergulaEvent.SetSpan(1.0f))
        assertTrue(h.state.leaking)
        assertEquals(1, h.stats.leakingCount)
        assertEquals(ReadingpergulaStage.Degraded, h.stage)
        assertEquals(ReadingpergulaMark.LEAKING, h.lastMark)
    }

    @Test
    fun `span exactly one point five does not leak`() {
        val h = ReadingpergulaHost()
        h.dispatch(ReadingpergulaEvent.SetColonnade(20))
        h.dispatch(ReadingpergulaEvent.SetSpan(1.5f))
        assertFalse(h.state.leaking)
        assertEquals(0, h.stats.leakingCount)
        assertEquals(ReadingpergulaStage.Ready, h.stage)
    }

    @Test
    fun `set span before colonnade is rejected and stays empty`() {
        val h = ReadingpergulaHost()
        h.dispatch(ReadingpergulaEvent.SetSpan(3f))
        assertEquals(ReadingpergulaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpergulaMark.REJECTED, h.lastMark)
        assertEquals(0.5f, h.state.spec.eaveSpanM, 1e-4f)
    }

    @Test
    fun `repeating same colonnade is idempotent and does not double count`() {
        val h = ReadingpergulaHost()
        h.dispatch(ReadingpergulaEvent.SetColonnade(12))
        h.dispatch(ReadingpergulaEvent.SetColonnade(12))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingpergulaMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.successCount)
        assertEquals(12, h.state.spec.colonnade)
    }

    @Test
    fun `full colonnade and full span yield full shade`() {
        val h = ReadingpergulaHost()
        h.dispatch(ReadingpergulaEvent.SetColonnade(40))
        h.dispatch(ReadingpergulaEvent.SetSpan(6f))
        assertEquals(1f, h.state.shade, 1e-4f)
    }

    @Test
    fun `mid colonnade and mid span yield half shade`() {
        val h = ReadingpergulaHost()
        h.dispatch(ReadingpergulaEvent.SetColonnade(20))
        h.dispatch(ReadingpergulaEvent.SetSpan(3f))
        assertEquals(0.5f, h.state.shade, 1e-4f)
        assertEquals(ReadingpergulaStage.Ready, h.stage)
    }

    @Test
    fun `non finite span enters failed and later events are rejected`() {
        val h = ReadingpergulaHost()
        h.dispatch(ReadingpergulaEvent.SetColonnade(20))
        h.dispatch(ReadingpergulaEvent.SetSpan(Float.NaN))
        assertEquals(ReadingpergulaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingpergulaEvent.SetSpan(2f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpergulaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingpergulaHost()
        h.dispatch(ReadingpergulaEvent.SetColonnade(30))
        h.dispatch(ReadingpergulaEvent.SetSpan(1.0f))
        h.dispatch(ReadingpergulaEvent.Reset)
        assertEquals(ReadingpergulaStage.Empty, h.stage)
        assertFalse(h.state.leaking)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.leakingCount > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingpergulaHost()
        h.dispatch(ReadingpergulaEvent.SetColonnade(60))
        h.dispatch(ReadingpergulaEvent.SetColonnade(60))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingpergulaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
