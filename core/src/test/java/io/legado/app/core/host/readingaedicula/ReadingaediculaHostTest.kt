package io.legado.app.core.host.readingaedicula

import io.legado.app.core.host.readingaedicula.ReadingaediculaEvent
import io.legado.app.core.host.readingaedicula.ReadingaediculaHost
import io.legado.app.core.host.readingaedicula.ReadingaediculaMark
import io.legado.app.core.host.readingaedicula.ReadingaediculaStage
import io.legado.app.core.host.readingaedicula.ReadingaediculaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 神龛小室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingaediculaHostTest {

    @Test
    fun `fresh host starts empty with zero focus and not spill`() {
        val h = ReadingaediculaHost()
        assertEquals(ReadingaediculaStage.Empty, h.stage)
        assertEquals(0f, h.state.focus, 1e-6f)
        assertFalse(h.state.spill)
    }

    @Test
    fun `set width lands ready with configured width`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetWidth(700))
        assertEquals(ReadingaediculaStage.Ready, h.stage)
        assertEquals(700, h.state.spec.nicheWidthMm)
    }

    @Test
    fun `seven hundred width one lamp computes full focus`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetWidth(700))
        h.dispatch(ReadingaediculaEvent.SetLamps(1))
        assertEquals(1f, h.state.focus, 1e-6f)
        assertEquals(ReadingaediculaStage.Ready, h.stage)
    }

    @Test
    fun `fourteen hundred width two lamps computes full focus`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetWidth(1400))
        h.dispatch(ReadingaediculaEvent.SetLamps(2))
        assertEquals(1f, h.state.focus, 1e-6f)
    }

    @Test
    fun `six hundred width two lamps per lamp three hundred stays not spill`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetWidth(600))
        h.dispatch(ReadingaediculaEvent.SetLamps(2))
        assertFalse(h.state.spill)
        assertEquals(0, h.stats.spillCount)
    }

    @Test
    fun `one thousand width five lamps per lamp two hundred spills`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetWidth(1000))
        h.dispatch(ReadingaediculaEvent.SetLamps(5))
        assertTrue(h.state.spill)
        assertEquals(1, h.stats.spillCount)
        assertEquals(ReadingaediculaStage.Degraded, h.stage)
        assertEquals(ReadingaediculaMark.SPILL, h.lastMark)
    }

    @Test
    fun `width below six hundred and above three thousand both clamp`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetWidth(100))
        assertEquals(600, h.state.spec.nicheWidthMm)
        h.dispatch(ReadingaediculaEvent.SetWidth(5000))
        assertEquals(3000, h.state.spec.nicheWidthMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingaediculaStage.Degraded, h.stage)
    }

    @Test
    fun `lamps below zero and above six both clamp`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetWidth(1000))
        h.dispatch(ReadingaediculaEvent.SetLamps(-2))
        assertEquals(0, h.state.spec.lamps)
        h.dispatch(ReadingaediculaEvent.SetLamps(9))
        assertEquals(6, h.state.spec.lamps)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `lamps before width is rejected and stays empty`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetLamps(2))
        assertEquals(ReadingaediculaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingaediculaMark.REJECTED, h.lastMark)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `repeated same width and lamps are idempotent`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetWidth(1000))
        h.dispatch(ReadingaediculaEvent.SetLamps(2))
        h.dispatch(ReadingaediculaEvent.SetWidth(1000))
        h.dispatch(ReadingaediculaEvent.SetLamps(2))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `zero lamps divides by one guard`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetWidth(700))
        h.dispatch(ReadingaediculaEvent.SetLamps(0))
        assertEquals(1f, h.state.focus, 1e-6f)
        assertFalse(h.state.spill)
    }

    @Test
    fun `spill flips off when lamps reduced`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetWidth(1000))
        h.dispatch(ReadingaediculaEvent.SetLamps(5))
        assertTrue(h.state.spill)
        h.dispatch(ReadingaediculaEvent.SetLamps(2))
        assertFalse(h.state.spill)
        assertEquals(1, h.stats.spillCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetWidth(100))
        h.dispatch(ReadingaediculaEvent.SetLamps(9))
        h.dispatch(ReadingaediculaEvent.Reset)
        assertEquals(ReadingaediculaStage.Empty, h.stage)
        assertEquals(0, h.state.spec.nicheWidthMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetWidth(100))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingaediculaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `focus partial value for three lamps`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetWidth(700))
        h.dispatch(ReadingaediculaEvent.SetLamps(3))
        assertEquals(233, h.state.spec.nicheWidthMm / h.state.spec.lamps)
        assertEquals(233f / 700f, h.state.focus, 1e-6f)
        assertTrue(h.state.focus > 0f)
        assertTrue(h.state.focus < 1f)
        assertFalse(h.state.spill)
    }

    @Test
    fun `event total accumulates and reset zeroes snapshot`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetWidth(700))
        h.dispatch(ReadingaediculaEvent.SetLamps(1))
        h.dispatch(ReadingaediculaEvent.SetLamps(2))
        assertEquals(3, h.stats.eventTotal)
        h.dispatch(ReadingaediculaEvent.Reset)
        assertEquals(0f, h.state.focus, 1e-6f)
        assertFalse(h.state.spill)
        assertEquals(0, h.state.spec.nicheWidthMm)
        assertEquals(0, h.state.spec.lamps)
    }

    @Test
    fun `second width dispatch does not double count spill`() {
        val h = ReadingaediculaHost()
        h.dispatch(ReadingaediculaEvent.SetWidth(1000))
        h.dispatch(ReadingaediculaEvent.SetLamps(5))
        assertEquals(1, h.stats.spillCount)
        h.dispatch(ReadingaediculaEvent.SetWidth(1200))
        assertEquals(1, h.stats.spillCount)
    }
}
