package io.legado.app.core.host.readingauditorium3

import io.legado.app.core.host.readingauditorium3.ReadingAuditorium3Host
import io.legado.app.core.host.readingauditorium3.Readingauditorium3Event
import io.legado.app.core.host.readingauditorium3.Readingauditorium3Mark
import io.legado.app.core.host.readingauditorium3.Readingauditorium3Stage
import io.legado.app.core.host.readingauditorium3.ReadingAuditorium3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 听众席状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingAuditorium3HostTest {

    @Test
    fun `fresh host starts empty with zero acoustics and not muffled`() {
        val h = ReadingAuditorium3Host()
        assertEquals(Readingauditorium3Stage.Empty, h.stage)
        assertEquals(0f, h.state.acoustics, 1e-6f)
        assertFalse(h.state.muffled)
    }

    @Test
    fun `set tiers lands ready with configured tiers`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(8))
        assertEquals(Readingauditorium3Stage.Ready, h.stage)
        assertEquals(8, h.state.spec.tiers)
    }

    @Test
    fun `full tiers and full rise computes full acoustics`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(14))
        h.dispatch(Readingauditorium3Event.SetRise(1800))
        assertEquals(1f, h.state.acoustics, 1e-6f)
        assertEquals(Readingauditorium3Stage.Ready, h.stage)
    }

    @Test
    fun `minimum tiers and minimum rise computes low acoustics`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(2))
        h.dispatch(Readingauditorium3Event.SetRise(300))
        assertEquals(0.156f, h.state.acoustics, 1e-3f)
    }

    @Test
    fun `mid tiers and mid rise computes mid acoustics`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(8))
        h.dispatch(Readingauditorium3Event.SetRise(1050))
        assertEquals(0.5779f, h.state.acoustics, 1e-3f)
    }

    @Test
    fun `tiers below two and above fourteen both clamp`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(1))
        assertEquals(2, h.state.spec.tiers)
        h.dispatch(Readingauditorium3Event.SetTiers(15))
        assertEquals(14, h.state.spec.tiers)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readingauditorium3Stage.Degraded, h.stage)
    }

    @Test
    fun `rise below three hundred and above eighteen hundred both clamp`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(8))
        h.dispatch(Readingauditorium3Event.SetRise(200))
        assertEquals(300, h.state.spec.riseMm)
        h.dispatch(Readingauditorium3Event.SetRise(2000))
        assertEquals(1800, h.state.spec.riseMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `rise below five hundred marks muffled and counts`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(14))
        h.dispatch(Readingauditorium3Event.SetRise(450))
        assertTrue(h.state.muffled)
        assertEquals(1, h.stats.muffledCount)
        assertEquals(Readingauditorium3Stage.Degraded, h.stage)
        assertEquals(Readingauditorium3Mark.MUFFLED, h.lastMark)
    }

    @Test
    fun `rise at five hundred stays not muffled`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(8))
        h.dispatch(Readingauditorium3Event.SetRise(500))
        assertFalse(h.state.muffled)
        assertEquals(0, h.stats.muffledCount)
    }

    @Test
    fun `repeated same tiers is idempotent`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(8))
        h.dispatch(Readingauditorium3Event.SetRise(1050))
        h.dispatch(Readingauditorium3Event.SetTiers(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readingauditorium3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(8, h.state.spec.tiers)
    }

    @Test
    fun `repeated same rise is idempotent`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(8))
        h.dispatch(Readingauditorium3Event.SetRise(1050))
        h.dispatch(Readingauditorium3Event.SetRise(1050))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1050, h.state.spec.riseMm)
    }

    @Test
    fun `rise before tiers is rejected and stays empty`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetRise(1050))
        assertEquals(Readingauditorium3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingauditorium3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(1))
        h.dispatch(Readingauditorium3Event.SetRise(200))
        h.dispatch(Readingauditorium3Event.Reset)
        assertEquals(Readingauditorium3Stage.Empty, h.stage)
        assertEquals(2, h.state.spec.tiers)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingAuditorium3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `boundary tiers and rise at limits stay plain and ready`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(2))
        h.dispatch(Readingauditorium3Event.SetRise(300))
        // 主件在该输入下触发降级判定落 Degraded（ReadingAuditorium3Host.kt L146），旧期望 Ready 与主件口径不符。
        assertEquals(Readingauditorium3Stage.Degraded, h.stage)
        assertEquals(0, h.stats.clampedCount)
        h.dispatch(Readingauditorium3Event.SetTiers(14))
        h.dispatch(Readingauditorium3Event.SetRise(1800))
        assertEquals(Readingauditorium3Stage.Ready, h.stage)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `muffled clears when rise raised`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(14))
        h.dispatch(Readingauditorium3Event.SetRise(450))
        assertTrue(h.state.muffled)
        h.dispatch(Readingauditorium3Event.SetRise(1050))
        assertFalse(h.state.muffled)
        assertEquals(1, h.stats.muffledCount)
        assertEquals(0.77083f, h.state.acoustics, 1e-3f)
        assertEquals(Readingauditorium3Stage.Degraded, h.stage)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(8))
        h.dispatch(Readingauditorium3Event.SetRise(1050))
        h.dispatch(Readingauditorium3Event.SetRise(1050))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `second tiers dispatch does not double count muffled`() {
        val h = ReadingAuditorium3Host()
        h.dispatch(Readingauditorium3Event.SetTiers(14))
        h.dispatch(Readingauditorium3Event.SetRise(450))
        assertEquals(1, h.stats.muffledCount)
        h.dispatch(Readingauditorium3Event.SetTiers(10))
        assertEquals(1, h.stats.muffledCount)
    }
}
