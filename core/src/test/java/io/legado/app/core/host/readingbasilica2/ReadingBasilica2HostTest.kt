package io.legado.app.core.host.readingbasilica2

import io.legado.app.core.host.readingbasilica2.Readingbasilica2Event
import io.legado.app.core.host.readingbasilica2.ReadingBasilica2Host
import io.legado.app.core.host.readingbasilica2.Readingbasilica2Mark
import io.legado.app.core.host.readingbasilica2.Readingbasilica2Stage
import io.legado.app.core.host.readingbasilica2.Readingbasilica2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 巴西利卡状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingBasilica2HostTest {

    @Test
    fun `fresh host starts empty with zero grandeur and not squat`() {
        val h = ReadingBasilica2Host()
        assertEquals(Readingbasilica2Stage.Empty, h.stage)
        assertEquals(0f, h.state.grandeur, 1e-6f)
        assertFalse(h.state.squat)
    }

    @Test
    fun `set naves lands ready with configured naves`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(3))
        assertEquals(Readingbasilica2Stage.Ready, h.stage)
        assertEquals(3, h.state.spec.naves)
    }

    @Test
    fun `full naves and full span computes full grandeur`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(5))
        h.dispatch(Readingbasilica2Event.SetSpan(24000))
        assertEquals(1f, h.state.grandeur, 1e-6f)
        assertEquals(Readingbasilica2Stage.Ready, h.stage)
    }

    @Test
    fun `low naves and small span computes baseline grandeur`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(1))
        h.dispatch(Readingbasilica2Event.SetSpan(6000))
        assertEquals(0.2325f, h.state.grandeur, 1e-3f)
    }

    @Test
    fun `mid values compute halfway grandeur`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(3))
        h.dispatch(Readingbasilica2Event.SetSpan(15000))
        assertEquals(0.6163f, h.state.grandeur, 1e-3f)
    }

    @Test
    fun `naves below one and above five both clamp`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(0))
        assertEquals(1, h.state.spec.naves)
        h.dispatch(Readingbasilica2Event.SetNaves(9))
        assertEquals(5, h.state.spec.naves)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readingbasilica2Stage.Degraded, h.stage)
    }

    @Test
    fun `span below six thousand and above twenty four thousand both clamp`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(3))
        h.dispatch(Readingbasilica2Event.SetSpan(3000))
        assertEquals(6000, h.state.spec.spanMm)
        h.dispatch(Readingbasilica2Event.SetSpan(30000))
        assertEquals(24000, h.state.spec.spanMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `span eight thousand marks squat and counts`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(3))
        h.dispatch(Readingbasilica2Event.SetSpan(8000))
        assertTrue(h.state.squat)
        assertEquals(1, h.stats.squatCount)
        assertEquals(Readingbasilica2Stage.Degraded, h.stage)
        assertEquals(Readingbasilica2Mark.SQUAT, h.lastMark)
    }

    @Test
    fun `span nine thousand stays not squat`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(3))
        h.dispatch(Readingbasilica2Event.SetSpan(9000))
        assertFalse(h.state.squat)
        assertEquals(0, h.stats.squatCount)
    }

    @Test
    fun `repeated same naves is idempotent and state unchanged`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(3))
        val before = h.state.grandeur
        h.dispatch(Readingbasilica2Event.SetNaves(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingbasilica2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.grandeur, 1e-6f)
        assertEquals(3, h.state.spec.naves)
    }

    @Test
    fun `repeated same span is idempotent`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(3))
        h.dispatch(Readingbasilica2Event.SetSpan(15000))
        h.dispatch(Readingbasilica2Event.SetSpan(15000))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(15000, h.state.spec.spanMm)
    }

    @Test
    fun `span before naves is rejected and stays empty`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetSpan(15000))
        assertEquals(Readingbasilica2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
        assertEquals(Readingbasilica2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `second rejected event still counts rejection without success`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetSpan(8000))
        h.dispatch(Readingbasilica2Event.SetSpan(9000))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
        assertEquals(0, h.state.spec.spanMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(0))
        h.dispatch(Readingbasilica2Event.SetSpan(30000))
        h.dispatch(Readingbasilica2Event.Reset)
        assertEquals(Readingbasilica2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.naves)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Readingbasilica2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `naves only leaves grandeur zero and squat false under guard`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(5))
        assertEquals(Readingbasilica2Stage.Ready, h.stage)
        assertEquals(0f, h.state.grandeur, 1e-6f)
        assertFalse(h.state.squat)
    }

    @Test
    fun `squat clears when span raised`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(3))
        h.dispatch(Readingbasilica2Event.SetSpan(8000))
        assertTrue(h.state.squat)
        h.dispatch(Readingbasilica2Event.SetSpan(15000))
        assertFalse(h.state.squat)
        assertEquals(1, h.stats.squatCount)
        assertEquals(0.6163f, h.state.grandeur, 1e-3f)
        assertEquals(Readingbasilica2Stage.Degraded, h.stage)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(3))
        h.dispatch(Readingbasilica2Event.SetSpan(15000))
        h.dispatch(Readingbasilica2Event.SetSpan(15000))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `second naves dispatch does not double count squat`() {
        val h = ReadingBasilica2Host()
        h.dispatch(Readingbasilica2Event.SetNaves(3))
        h.dispatch(Readingbasilica2Event.SetSpan(8000))
        assertEquals(1, h.stats.squatCount)
        h.dispatch(Readingbasilica2Event.SetNaves(2))
        assertEquals(1, h.stats.squatCount)
    }
}
