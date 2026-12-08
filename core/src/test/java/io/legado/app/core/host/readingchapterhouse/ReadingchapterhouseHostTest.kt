package io.legado.app.core.host.readingchapterhouse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读议事厅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingchapterhouseHostTest {

    @Test
    fun `fresh host starts empty with zero efficiency and no overtime`() {
        val h = ReadingchapterhouseHost()
        assertEquals(ReadingchapterhouseStage.Empty, h.stage)
        assertEquals(0f, h.state.efficiency, 1e-4f)
        assertFalse(h.state.overtime)
    }

    @Test
    fun `set seats seeds condition and lands ready`() {
        val h = ReadingchapterhouseHost()
        h.dispatch(ReadingchapterhouseEvent.SetSeats(20))
        assertEquals(ReadingchapterhouseStage.Ready, h.stage)
        assertEquals(20, h.state.spec.seatCount)
    }

    @Test
    fun `standard seats and minutes compute half efficiency without overtime`() {
        val h = ReadingchapterhouseHost()
        h.dispatch(ReadingchapterhouseEvent.SetSeats(20))
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(120))
        // 20/40×0.4 + (1−120/240)×0.6 = 0.20 + 0.30 = 0.5，不判超时。
        assertEquals(0.5f, h.state.efficiency, 1e-4f)
        assertFalse(h.state.overtime)
        assertEquals(ReadingchapterhouseStage.Ready, h.stage)
    }

    @Test
    fun `seats below three clamps to three and above forty clamps to forty`() {
        val h = ReadingchapterhouseHost()
        h.dispatch(ReadingchapterhouseEvent.SetSeats(-5))
        assertEquals(3, h.state.spec.seatCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingchapterhouseMark.CLAMPED, h.lastMark)
        assertEquals(ReadingchapterhouseStage.Degraded, h.stage)
        h.dispatch(ReadingchapterhouseEvent.SetSeats(60))
        assertEquals(40, h.state.spec.seatCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `minutes below ten clamps to ten and above two forty clamps to two forty`() {
        val h = ReadingchapterhouseHost()
        h.dispatch(ReadingchapterhouseEvent.SetSeats(20))
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(5))
        assertEquals(10, h.state.spec.sessionMinutes)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(300))
        assertEquals(240, h.state.spec.sessionMinutes)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `minutes above one eighty marks overtime and degrades`() {
        val h = ReadingchapterhouseHost()
        h.dispatch(ReadingchapterhouseEvent.SetSeats(20))
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(200))
        assertTrue(h.state.overtime)
        assertEquals(1, h.stats.overtimeCount)
        assertEquals(ReadingchapterhouseMark.OVERTIME, h.lastMark)
        assertEquals(ReadingchapterhouseStage.Degraded, h.stage)
    }

    @Test
    fun `minutes exactly one eighty does not overtime`() {
        val h = ReadingchapterhouseHost()
        h.dispatch(ReadingchapterhouseEvent.SetSeats(20))
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(180))
        assertFalse(h.state.overtime)
        assertEquals(ReadingchapterhouseMark.PLAIN, h.lastMark)
    }

    @Test
    fun `full seats and short session yield near full efficiency`() {
        val h = ReadingchapterhouseHost()
        h.dispatch(ReadingchapterhouseEvent.SetSeats(40))
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(10))
        // 40/40×0.4 + (1−10/240)×0.6 = 0.40 + 0.575 = 0.975。
        assertEquals(0.975f, h.state.efficiency, 1e-4f)
        assertFalse(h.state.overtime)
    }

    @Test
    fun `minimal seats and full session yield low efficiency`() {
        val h = ReadingchapterhouseHost()
        h.dispatch(ReadingchapterhouseEvent.SetSeats(3))
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(240))
        // 3/40×0.4 + (1−240/240)×0.6 = 0.03 + 0 = 0.03。
        assertEquals(0.03f, h.state.efficiency, 1e-4f)
        assertTrue(h.state.overtime)
    }

    @Test
    fun `repeating same seats and minutes is idempotent`() {
        val h = ReadingchapterhouseHost()
        h.dispatch(ReadingchapterhouseEvent.SetSeats(20))
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(120))
        h.dispatch(ReadingchapterhouseEvent.SetSeats(20))
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(120))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingchapterhouseMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.efficiency, 1e-4f)
    }

    @Test
    fun `set minutes before seats is rejected and stays empty`() {
        val h = ReadingchapterhouseHost()
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(120))
        assertEquals(ReadingchapterhouseStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingchapterhouseMark.REJECTED, h.lastMark)
    }

    @Test
    fun `degraded sticky until reset after overtime returns to compliant minutes`() {
        val h = ReadingchapterhouseHost()
        h.dispatch(ReadingchapterhouseEvent.SetSeats(20))
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(200))
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(120))
        assertFalse(h.state.overtime)
        assertEquals(ReadingchapterhouseStage.Degraded, h.stage)
        h.dispatch(ReadingchapterhouseEvent.Reset)
        assertEquals(ReadingchapterhouseStage.Empty, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingchapterhouseHost()
        h.dispatch(ReadingchapterhouseEvent.SetSeats(20))
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(120))
        h.dispatch(ReadingchapterhouseEvent.Reset)
        assertEquals(ReadingchapterhouseStage.Empty, h.stage)
        assertEquals(0f, h.state.efficiency, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingchapterhouseHost()
        h.dispatch(ReadingchapterhouseEvent.SetSeats(-5))
        h.dispatch(ReadingchapterhouseEvent.SetSeats(20))
        h.dispatch(ReadingchapterhouseEvent.SetSeats(20))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingchapterhouseStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingchapterhouseHost()
        h.dispatch(ReadingchapterhouseEvent.SetSeats(20))
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(120))
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(120))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `gate minutes compute mid efficiency without overtime`() {
        val h = ReadingchapterhouseHost()
        h.dispatch(ReadingchapterhouseEvent.SetSeats(20))
        h.dispatch(ReadingchapterhouseEvent.SetMinutes(180))
        assertEquals(0.35f, h.state.efficiency, 1e-4f)
        assertFalse(h.state.overtime)
    }
}
